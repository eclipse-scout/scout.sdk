/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.scout.sdk.core.typescript.testing.spi;

import static java.util.Collections.emptyList;
import static java.util.stream.Collectors.toCollection;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;
import static org.eclipse.scout.sdk.core.util.Ensure.newFail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.AbstractMap.SimpleEntry;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.eclipse.scout.sdk.core.typescript.TypeScriptTypes;
import org.eclipse.scout.sdk.core.typescript.model.api.IConstantValue;
import org.eclipse.scout.sdk.core.typescript.model.api.IConstantValue.ConstantValueType;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType;
import org.eclipse.scout.sdk.core.typescript.model.api.IDataType.DataTypeFlavor;
import org.eclipse.scout.sdk.core.typescript.model.api.IES6Class;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeElement;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeElement.ExportType;
import org.eclipse.scout.sdk.core.typescript.model.api.INodeModule;
import org.eclipse.scout.sdk.core.typescript.model.api.Modifier;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.ES6ClassImplementor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.FieldImplementor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.FunctionImplementor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.NodeModuleImplementor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.ObjectLiteralImplementor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.PackageJsonImplementor;
import org.eclipse.scout.sdk.core.typescript.model.api.internal.TypeOfImplementor;
import org.eclipse.scout.sdk.core.typescript.model.spi.DataTypeOwnerSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.DataTypeSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.ES6ClassSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.FieldSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.FunctionSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeElementSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeModuleSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.NodeModulesProviderSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.ObjectLiteralSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.PackageJsonSpi;
import org.eclipse.scout.sdk.core.typescript.model.spi.TypeOfSpi;
import org.eclipse.scout.sdk.core.util.Ensure;
import org.eclipse.scout.sdk.core.util.FinalValue;
import org.eclipse.scout.sdk.core.util.SdkException;
import org.eclipse.scout.sdk.core.util.Strings;
import org.eclipse.scout.sdk.core.util.Xml;
import org.mockito.stubbing.Answer;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public class TestingNodeModulesProviderSpi implements NodeModulesProviderSpi {
  public static final String TAG_NAME_FILE = "file";
  public static final String TAG_NAME_MODULE = "module";
  public static final String TAG_NAME_EXPORT = "export";
  public static final String TAG_NAME_INDEX = "index";
  public static final String TAG_NAME_REF = "ref";
  public static final String TAG_NAME_FIELD = "field";
  public static final String TAG_NAME_MODIFIER = "modifier";
  public static final String TAG_NAME_DATA_TYPE = "dataType";
  public static final String TAG_NAME_CLASS = "class";
  public static final String TAG_NAME_SUPER_CLASS = "superClass";
  public static final String TAG_NAME_TYPE_ALIAS = "typeAlias";
  public static final String TAG_NAME_TYPE_ARGUMENT = "typeArgument";
  public static final String TAG_NAME_TYPE_OF = "typeOf";
  public static final String TAG_NAME_FUNCTION = "function";
  public static final String TAG_NAME_OBJECT_LITERAL = "objectLiteral";
  public static final String TAG_NAME_PROPERTY = "property";
  public static final String TAG_NAME_CONSTANT_VALUE = "constantValue";
  public static final String TAG_NAME_TYPE = "type";
  public static final String TAG_NAME_VALUE = "value";

  private final Map<String, P_ModuleEntry> m_modules = new ConcurrentHashMap<>();

  @Override
  public Optional<NodeModuleSpi> create(Path xmlFile) {
    try {
      var rootElement = Xml.get(xmlFile).getDocumentElement();
      Ensure.isTrue(TAG_NAME_MODULE.equals(rootElement.getLocalName()), "Wrong root tag. Expected: '{}'.", TAG_NAME_MODULE);
      return Optional.of(getOrCreateModule(rootElement, xmlFile));
    }
    catch (IOException e) {
      throw new SdkException("Error reading XML file '{}'.", xmlFile, e);
    }
  }

  /**
   * Removes all modules defined in the given XML file.
   */
  @Override
  public Set<NodeModuleSpi> remove(Path changedPath) {
    return removeModules(entry -> changedPath.equals(entry.xmlFile()));
  }

  @Override
  public Set<NodeModuleSpi> clear() {
    return removeModules(entry -> true);
  }

  private Set<NodeModuleSpi> removeModules(Predicate<P_ModuleEntry> filter) {
    return m_modules.entrySet().stream()
        .filter(e -> filter.test(e.getValue()))
        .filter(e -> m_modules.remove(e.getKey(), e.getValue()))
        .map(e -> e.getValue().module())
        .collect(toSet());
  }

  private NodeModuleSpi getOrCreateModule(Element moduleElement, Path xmlFile) {
    var name = Ensure.notBlank(moduleElement.getAttribute("name"));
    var version = Strings.notBlank(moduleElement.getAttribute("version")).orElse("0.0.1");
    var index = Xml.firstChildElement(moduleElement, TAG_NAME_INDEX)
        .map(Node::getTextContent)
        .orElse(null);
    var subModules = Xml.childElementsWithTagName(moduleElement, TAG_NAME_MODULE);
    var exports = Xml.childElementsWithTagName(moduleElement, TAG_NAME_EXPORT);
    return getOrCreateModule(name, version, index, subModules, exports, xmlFile);
  }

  public Optional<NodeModuleSpi> getOrCreateModule(String name, String version) {
    return Optional.of(getOrCreateModule(name, version, null, emptyList(), emptyList(), null));
  }

  private NodeModuleSpi getOrCreateModule(String name, String version, CharSequence index, Collection<Element> subModules, Collection<Element> exports, Path xmlFile) {
    var existing = m_modules.get(name);
    if (existing != null) {
      return existing.module();
    }
    var created = new P_ModuleEntry(createModule(name, version, index, subModules, exports, xmlFile), xmlFile);
    return Objects.requireNonNullElse(m_modules.putIfAbsent(name, created), created).module();
  }

  private NodeModuleSpi createModule(String name, String version, CharSequence index, Collection<Element> subModules, Collection<Element> exports, Path xmlFile) {
    var moduleSpi = createNodeModule(name, version, index);
    var dependencies = subModules.stream()
        .map(subModule -> getOrCreateModule(subModule, xmlFile))
        .collect(toCollection(LinkedHashSet::new));
    var packageJsonSpi = moduleSpi.packageJson();
    when(packageJsonSpi.dependencies()).thenReturn(dependencies);
    var elements = exports.stream()
        .map(e -> createExport(e, moduleSpi))
        .collect(toMap(SimpleEntry::getKey, SimpleEntry::getValue, Ensure::failOnDuplicates, LinkedHashMap::new));
    when(moduleSpi.elements()).thenReturn(elements);
    var exportedElements = elements.entrySet().stream()
        .flatMap(e -> e.getValue().stream().map(exportName -> new SimpleEntry<>(exportName, e.getKey())))
        .collect(toMap(SimpleEntry::getKey, SimpleEntry::getValue, Ensure::failOnDuplicates, LinkedHashMap::new));
    when(moduleSpi.exports()).thenReturn(exportedElements);

    var classes = elements.keySet().stream()
        .filter(ES6ClassSpi.class::isInstance)
        .map(ES6ClassSpi.class::cast)
        .toList();
    when(moduleSpi.classes()).thenReturn(classes);

    return moduleSpi;
  }

  public static NodeModuleSpi createNodeModule(String name, String version, CharSequence index) {
    var packageJsonSpi = mock(PackageJsonSpi.class);
    var packageJsonContent = """
        {
          "name": "%s",
          "version": "%s"
        }
        """.formatted(name, version);
    when(packageJsonSpi.getString(eq("name"))).thenReturn(name);
    when(packageJsonSpi.getString(eq("version"))).thenReturn(version);
    when(packageJsonSpi.content()).thenAnswer(invocation -> new ByteArrayInputStream(packageJsonContent.getBytes(StandardCharsets.UTF_8)));
    when(packageJsonSpi.source()).thenCallRealMethod();

    var packageJsonApi = new PackageJsonImplementor(packageJsonSpi) {
      @Override
      public Optional<CharSequence> mainContent() {
        return Optional.ofNullable(index);
      }
    };
    when(packageJsonSpi.api()).thenReturn(packageJsonApi);

    var moduleSpi = mock(NodeModuleSpi.class);
    var moduleApi = new NodeModuleImplementor(moduleSpi, packageJsonSpi);
    when(moduleSpi.api()).thenReturn(moduleApi);
    when(moduleSpi.containingModule()).thenReturn(moduleSpi);
    when(moduleSpi.packageJson()).thenReturn(packageJsonSpi);
    when(moduleSpi.nodeElementFactory()).thenReturn(new TestingNodeElementFactorySpi(moduleSpi));
    when(packageJsonSpi.containingModule()).thenReturn(moduleSpi);

    return moduleSpi;
  }

  private static ES6ClassSpi createClass(Element classElement, NodeModuleSpi moduleSpi) {
    var name = classElement.getAttribute("name");
    var spi = mock(ES6ClassSpi.class);
    when(spi.name()).thenReturn(name);
    var result = new ES6ClassImplementor(spi);
    when(spi.api()).thenReturn(result);
    when(spi.flavor()).thenReturn(DataTypeFlavor.Single);
    when(spi.withoutTypeArguments()).thenReturn(spi);
    when(spi.containingModule()).thenReturn(moduleSpi);
    when(spi.exportType()).thenReturn(ExportType.NAMED);
    when(spi.createDataType(anyString())).thenAnswer(invocation -> getOrCreateDataType(invocation.getArgument(0), moduleSpi));
    var isEnum = Boolean.parseBoolean(classElement.getAttribute("enum"));
    when(spi.isEnum()).thenReturn(isEnum);
    var typeAliasElement = Xml.firstChildElement(classElement, TAG_NAME_TYPE_ALIAS);
    when(spi.isTypeAlias()).thenReturn(typeAliasElement.isPresent());
    when(spi.aliasedDataType()).thenAnswer(cached(() -> typeAliasElement.map(alias -> resolveDataType(alias, moduleSpi))));
    when(spi.childTypes()).thenAnswer(invocation -> spi.aliasedDataType().stream().toList());

    var fields = Xml.childElementsWithTagName(classElement, TAG_NAME_FIELD).stream()
        .map(f -> createField(f, moduleSpi))
        .toList();
    when(spi.fields()).thenReturn(fields);

    var superClassRef = Xml.firstChildElement(classElement, TAG_NAME_SUPER_CLASS)
        .map(superClass -> requiredChild(superClass, TAG_NAME_REF));
    when(spi.superClass()).thenAnswer(cached(() -> superClassRef.map(ref -> resolveRefSpi(ref, moduleSpi, ES6ClassSpi.class))));

    createContainingFile(classElement, spi);

    return spi;
  }

  private static FieldSpi createField(Element fieldElement, NodeModuleSpi moduleSpi) {
    var name = fieldElement.getAttribute("name");
    var spi = mock(FieldSpi.class);
    when(spi.name()).thenReturn(name);
    var result = new FieldImplementor(spi);
    when(spi.api()).thenReturn(result);
    when(spi.exportType()).thenReturn(ExportType.NONE);
    when(spi.containingModule()).thenReturn(moduleSpi);

    var modifiers = Xml.childElementsWithTagName(fieldElement, TAG_NAME_MODIFIER).stream()
        .map(TestingNodeModulesProviderSpi::createModifier)
        .collect(toSet());
    when(spi.hasModifier(any(Modifier.class))).thenAnswer(invocation -> modifiers.contains(invocation.<Modifier> getArgument(0)));

    var constantValue = Xml.firstChildElement(fieldElement, TAG_NAME_CONSTANT_VALUE)
        .map(cv -> createConstantValue(cv, moduleSpi, name))
        .orElse(null);
    when(spi.constantValue()).thenReturn(constantValue);
    if (constantValue != null) {
      when(spi.dataType()).thenAnswer(invocation -> constantValue.dataType().map(IDataType::spi).orElse(null));
    }
    else {
      Xml.firstChildElement(fieldElement, TAG_NAME_DATA_TYPE)
          .ifPresent(dataType -> when(spi.dataType()).thenAnswer(cached(() -> resolveDataType(dataType, moduleSpi))));
    }
    createContainingFile(fieldElement, spi);

    return spi;
  }

  private static Modifier createModifier(Element modifierElement) {
    return Modifier.valueOf(modifierElement.getAttribute("name"));
  }

  private static SimpleEntry<NodeElementSpi, Set<String>> createExport(Element exportElement, NodeModuleSpi moduleSpi) {
    var exportName = exportElement.getAttribute("name");
    var referencedElement = Xml.firstChildElement(exportElement, TAG_NAME_CLASS)
        .<NodeElementSpi> map(c -> createClass(c, moduleSpi))
        .orElseGet(() -> createFunction(requiredChild(exportElement, TAG_NAME_FUNCTION), moduleSpi));
    return new SimpleEntry<>(referencedElement, Collections.singleton(exportName));
  }

  private static FunctionSpi createFunction(Element functionElement, NodeModuleSpi moduleSpi) {
    var name = functionElement.getAttribute("name");
    var spi = mock(FunctionSpi.class);
    when(spi.name()).thenReturn(name);
    var result = new FunctionImplementor(spi);
    when(spi.api()).thenReturn(result);
    when(spi.exportType()).thenReturn(ExportType.NAMED);
    when(spi.containingModule()).thenReturn(moduleSpi);

    var resultingObjectLiteral = Xml.firstChildElement(functionElement, TAG_NAME_OBJECT_LITERAL)
        .map(ol -> createObjectLiteral(ol, moduleSpi));
    when(spi.resultingObjectLiteral()).thenReturn(resultingObjectLiteral);

    createContainingFile(functionElement, spi);

    return spi;
  }

  private static ObjectLiteralSpi createObjectLiteral(Element objectLiteralElement, NodeModuleSpi moduleSpi) {
    var spi = mock(ObjectLiteralSpi.class);
    when(spi.name()).thenReturn("");
    var result = new ObjectLiteralImplementor(spi);
    when(spi.api()).thenReturn(result);
    when(spi.containingModule()).thenReturn(moduleSpi);
    when(spi.exportType()).thenReturn(ExportType.NONE);
    when(spi.createDataType(anyString())).thenAnswer(invocation -> getOrCreateDataType(invocation.getArgument(0), moduleSpi));

    var properties = Xml.childElementsWithTagName(objectLiteralElement, TAG_NAME_PROPERTY).stream()
        .map(prop -> {
          var name = prop.getAttribute("name");
          return new SimpleEntry<>(name, createConstantValue(requiredChild(prop, TAG_NAME_CONSTANT_VALUE), moduleSpi, name));
        })
        .collect(toMap(SimpleEntry::getKey, SimpleEntry::getValue, (a, b) -> b, LinkedHashMap::new));
    when(spi.properties()).thenReturn(properties);

    createContainingFile(objectLiteralElement, spi);

    return spi;
  }

  private static void createContainingFile(Element nodeElement, NodeElementSpi spi) {
    var containingFile = Strings.notBlank(nodeElement.getAttribute(TAG_NAME_FILE))
        .map(Path::of);

    when(spi.containingFile()).thenReturn(containingFile);
  }

  private static IConstantValue createConstantValue(Element constantValueElement, NodeModuleSpi moduleSpi, String parentName) {
    var type = Xml.firstChildElement(constantValueElement, TAG_NAME_TYPE)
        .map(Node::getTextContent)
        .map(ConstantValueType::valueOf)
        .orElse(ConstantValueType.Unknown);
    return new P_ConstantValue(type, requiredChild(constantValueElement, TAG_NAME_VALUE), moduleSpi, parentName);
  }

  private static <T> T resolveRefSpi(Element refElement, NodeModuleSpi moduleSpi, Class<T> expectedType) {
    return castRef(resolveRef(refElement, moduleSpi.api()).spi(), refElement, expectedType);
  }

  private static INodeElement resolveRef(Element refElement, INodeModule module) {
    var refModuleName = refElement.getAttribute("module");
    var refModule = module.name().equals(refModuleName) ? module : module.packageJson().dependency(refModuleName)
        .orElseThrow(() -> newFail("Module '{}' is no dependency of module '{}'.", refModuleName, module.name()));
    var exportName = refElement.getAttribute("name");
    var export = refModule.export(exportName)
        .orElseThrow(() -> newFail("Module '{}' has no export '{}'.", refModuleName, exportName));
    if (!(export instanceof IES6Class es6Class)) {
      return export;
    }

    var refFieldElement = Xml.firstChildElement(refElement, TAG_NAME_FIELD);
    if (refFieldElement.isPresent()) {
      var fieldName = refFieldElement.orElseThrow().getAttribute("name");
      return es6Class.field(fieldName)
          .orElseThrow(() -> newFail("Class '{}' of module '{}' has no field '{}'.", exportName, refModuleName, fieldName));
    }

    var typeArguments = Xml.childElementsWithTagName(refElement, TAG_NAME_TYPE_ARGUMENT).stream()
        .map(e -> resolveDataType(e, module.spi()))
        .map(DataTypeSpi::api)
        .toList();
    return typeArguments.isEmpty() ? es6Class : module.nodeElementFactory().createClassWithTypeArguments(es6Class, typeArguments);
  }

  private static <T> T castRef(Object resolved, Element refElement, Class<T> expectedType) {
    Ensure.isTrue(expectedType.isInstance(resolved), "Reference to '{}' of module '{}' is no {}.", refElement.getAttribute("name"), refElement.getAttribute("module"), expectedType.getSimpleName());
    return expectedType.cast(resolved);
  }

  /**
   * @return The data type described by the content of the given element: a reference, a typeof or the name of the type.
   */
  private static DataTypeSpi resolveDataType(Element element, NodeModuleSpi moduleSpi) {
    return Xml.firstChildElement(element, TAG_NAME_REF)
        .map(ref -> resolveRefSpi(ref, moduleSpi, DataTypeSpi.class))
        .or(() -> Xml.firstChildElement(element, TAG_NAME_TYPE_OF)
            .map(typeOf -> createTypeOf(typeOf, moduleSpi)))
        .or(() -> Strings.notBlank(element.getTextContent())
            .map(name -> getOrCreateDataType(name.strip(), moduleSpi)))
        .orElseThrow(() -> newFail("Element '{}' requires a data type.", element.getTagName()));
  }

  private static DataTypeSpi getOrCreateDataType(String name, NodeModuleSpi moduleSpi) {
    return ((TestingNodeElementFactorySpi) moduleSpi.nodeElementFactory()).getOrCreateDataTypeSpi(name);
  }

  private static TypeOfSpi createTypeOf(Element typeOfElement, NodeModuleSpi moduleSpi) {
    var ref = requiredChild(typeOfElement, TAG_NAME_REF);
    var name = Xml.firstChildElement(ref, TAG_NAME_FIELD)
        .map(field -> ref.getAttribute("name") + '.' + field.getAttribute("name"))
        .orElseGet(() -> ref.getAttribute("name"));
    var spi = mock(TypeOfSpi.class);
    when(spi.name()).thenReturn("typeof " + name);
    var result = new TypeOfImplementor(spi);
    when(spi.api()).thenReturn(result);
    when(spi.exportType()).thenReturn(ExportType.NONE);
    when(spi.flavor()).thenReturn(DataTypeFlavor.Single);
    when(spi.containingModule()).thenReturn(moduleSpi);

    when(spi.dataTypeOwner()).thenAnswer(cached(() -> resolveRefSpi(ref, moduleSpi, DataTypeOwnerSpi.class)));
    when(spi.dataType()).thenCallRealMethod();
    when(spi.childTypes()).thenAnswer(invocation -> Stream.ofNullable(spi.dataType()).toList());

    return spi;
  }

  private static Element requiredChild(Element parent, String tagName) {
    return Xml.firstChildElement(parent, tagName)
        .orElseThrow(() -> newFail("Element '{}' requires a child element '{}'.", parent.getTagName(), tagName));
  }

  /**
   * @return An {@link Answer} that computes the value on the first call. All calls return the same instance.
   */
  private static <T> Answer<T> cached(Supplier<T> supplier) {
    var value = new FinalValue<T>();
    return invocation -> value.computeIfAbsentAndGet(supplier);
  }

  private record P_ModuleEntry(NodeModuleSpi module, Path xmlFile) {
  }

  private static final class P_ConstantValue implements IConstantValue {

    private final ConstantValueType m_type;
    private final Element m_valueElement;
    private final NodeModuleSpi m_module;
    private final String m_parentName;
    private final FinalValue<Object> m_value;

    private P_ConstantValue(ConstantValueType type, Element valueElement, NodeModuleSpi module, String parentName) {
      m_type = type;
      m_valueElement = valueElement;
      m_module = module;
      m_parentName = parentName;
      m_value = new FinalValue<>();
    }

    @Override
    public ConstantValueType type() {
      return m_type;
    }

    @Override
    public <T> Optional<T> convertTo(Class<T> expectedType) {
      return Optional.ofNullable(m_value.computeIfAbsentAndGet(this::computeValue))
          .filter(expectedType::isInstance)
          .map(expectedType::cast);
    }

    private Object computeValue() {
      return switch (m_type) {
        case Boolean -> Boolean.valueOf(m_valueElement.getTextContent());
        case Numeric -> new BigDecimal(m_valueElement.getTextContent());
        case String -> m_valueElement.getTextContent();
        case ES6Class -> {
          var ref = requiredChild(m_valueElement, TAG_NAME_REF);
          yield castRef(resolveRef(ref, m_module.api()), ref, IES6Class.class);
        }
        case ObjectLiteral -> createObjectLiteral(requiredChild(m_valueElement, TAG_NAME_OBJECT_LITERAL), m_module).api();
        case Array -> Xml.childElementsWithTagName(m_valueElement, TAG_NAME_CONSTANT_VALUE).stream()
            .map(element -> createConstantValue(element, m_module, m_parentName))
            .toArray(IConstantValue[]::new);
        case Unknown -> null;
      };
    }

    @Override
    public Optional<IDataType> dataType() {
      return switch (m_type) {
        case Boolean -> Optional.of(getOrCreateDataType(TypeScriptTypes._boolean, m_module).api());
        case Numeric -> Optional.of(getOrCreateDataType(TypeScriptTypes._number, m_module).api());
        case String -> Optional.of(getOrCreateDataType(TypeScriptTypes._string, m_module).api());
        case ObjectLiteral -> asObjectLiteral()
            .map(literal -> m_module.nodeElementFactory().createObjectLiteralDataType(m_parentName, literal.spi()).api());
        case ES6Class, Array, Unknown -> Optional.empty();
      };
    }

    @Override
    public Optional<Path> containingFile() {
      return Optional.empty();
    }
  }
}
