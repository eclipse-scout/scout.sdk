/*
 * Copyright (c) 2010, 2026 BSI Business Systems Integration AG
 *
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * AI Disclosure: This file was partially AI-generated.
 * The AI-generated portions are made available under CC0-1.0
 * and not subject to the project's licence.
 *
 * SPDX-License-Identifier: EPL-2.0 and CC0-1.0
 */
package formdata.client.extensions;

import org.eclipse.scout.rt.client.dto.Data;
import org.eclipse.scout.rt.client.extension.ui.basic.table.AbstractTableExtension;
import org.eclipse.scout.rt.client.extension.ui.form.AbstractFormExtension;
import org.eclipse.scout.rt.client.extension.ui.form.fields.groupbox.AbstractGroupBoxExtension;
import org.eclipse.scout.rt.client.ui.basic.table.columns.AbstractBigDecimalColumn;
import org.eclipse.scout.rt.platform.Order;

import formdata.client.ui.forms.SimpleTableForm;
import formdata.client.ui.forms.SimpleTableForm.MainBox;
import formdata.client.ui.forms.SimpleTableForm.MainBox.TestTableField;
import formdata.shared.extension.NestedTableExtensionData;

@Data(NestedTableExtensionData.class)
public class NestedTableExtension extends AbstractFormExtension<SimpleTableForm> {

  public NestedTableExtension(SimpleTableForm ownerForm) {
    super(ownerForm);
  }

  public class MainBoxExtension extends AbstractGroupBoxExtension<MainBox> {
    public MainBoxExtension(MainBox ownerBox) {
      super(ownerBox);
    }

    public class NestedTestTableExtension extends AbstractTableExtension<TestTableField.Table> {
      public NestedTestTableExtension(TestTableField.Table owner) {
        super(owner);
      }

      @Order(1000)
      public class ContributedColumn extends AbstractBigDecimalColumn {
      }
    }
  }
}
