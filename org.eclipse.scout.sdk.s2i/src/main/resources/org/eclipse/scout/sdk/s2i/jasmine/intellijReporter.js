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

/*
 * Preloaded with 'node --require' before the Scout CLI runs the specs (scout-scripts test:ci).
 * Wraps the Server and the Runner of jasmine-browser-runner to
 * - run only the specs below the selected suite or spec paths
 * - report the results as TeamCity service messages to the IntelliJ test runner.
 * For debugging, it also wraps the Chrome launcher of the Scout CLI to start Chrome with the debugging port of the IDE and to wait for the IDE debugger,
 * and disables the default timeout of the specs and the timeout for loading the page.
 * The spec bundle is built into the directory of the run, so that several runs of a module do not overwrite the files of each other.
 * A warning is written for each component to patch which does not exist, the specs run without the corresponding feature then.
 *
 * Preloading: 'node --require intellijReporter.js scout-scripts.js test:ci' runs this script to completion in the same process before the CLI starts.
 * The option precedes the script path and is therefore not part of the CLI's process.argv.
 * require() caches a module by its resolved file path and returns the same exports object to every caller. This script replaces properties of the
 * exports of jasmine-browser-runner, CdpDriver and the constants of the CLI, and the CLI later requires the same cached objects and uses the wrappers.
 * Requirements:
 * - the modules are resolved to the same files as by the CLI: they are resolved from the real directory of the CLI (e.g. in the pnpm store), not from the symbolic link in node_modules
 * - the patched modules are CommonJS: exports of ES modules are read-only
 *
 * Environment variables:
 * - SCOUT_JASMINE_CLI_DIR: directory of the @eclipse-scout/cli package
 * - SCOUT_JASMINE_RUN: JSON file in the directory of the run, with
 *   - paths: the paths (arrays of suite and spec descriptions) of the suites and specs to run, all specs if empty
 *   - moduleUrl: the URL of the module directory, part of the location hints
 * - SCOUT_JASMINE_DEBUG_PORT: remote debugging port of Chrome for the IDE debugger, not set if not debugging
 * - SCOUT_JASMINE_DEBUG_WAITING_MESSAGE: written when Chrome waits for the IDE debugger, the IDE attaches when it reads it
 * - SCOUT_JASMINE_DEBUG_REMOTE: 'true' if Node.js does not run on the machine of the IDE (WSL, Docker, SSH)
 */
'use strict';

const fs = require('fs');
const net = require('net');
const os = require('os');
const path = require('path');
const {isMainThread} = require('worker_threads');

const LOCATION_PROTOCOL = 'scoutjasmine';
const SETUP_ROUTE = '/__scout_intellij__';
const SETUP_FILE = '/setup.js';
const DEBUGGER_TIMEOUT_MS = 60000;
const SPEC_BUNDLE_NAME = 'spec-bundle'; // the IDE debugger pauses on the first line of the bundle with this name, see ScoutJasmineDebugRunner
const MAX_TIMER_DELAY_MS = 2 ** 31 - 1; // longest delay of setTimeout()

// the real directory (e.g. in the pnpm store) next to the dependencies of the CLI, which are the modules used by the CLI
const cliDir = fs.realpathSync(process.env.SCOUT_JASMINE_CLI_DIR);
const runFile = process.env.SCOUT_JASMINE_RUN;
const run = readRun(runFile);
const specPaths = run.paths || [];
const moduleUrl = run.moduleUrl;
const debugPort = Number(process.env.SCOUT_JASMINE_DEBUG_PORT) || null;
const debugRemote = process.env.SCOUT_JASMINE_DEBUG_REMOTE === 'true';
const debuggerWaitingMessage = process.env.SCOUT_JASMINE_DEBUG_WAITING_MESSAGE;

const setupScript = createSetupScript();

// forked processes and worker threads of the build inherit --require and execute this script too: only the process of the CLI is patched
const isCli = isMainThread && path.basename(process.argv[1] || '') === 'scout-scripts.js';
if (isCli) {
  patchOutputDir();
  patchJasmineBrowserRunner();
  if (debugPort) {
    checkSpecBundleName();
    patchChromeLauncher();
  }
}

/**
 * Builds the spec bundle into the directory of the run. It is deleted when the process exits.
 */
function patchOutputDir() {
  if (!runFile) {
    return;
  }
  const constants = requireOfCli('./scripts/constants.js');
  if (checkExists(constants?.outDir?.distTest, 'outDir.distTest of constants.js', 'Do not run the specs of a module several times at once, the runs use the same output directory.')) {
    const distTestDir = path.resolve(path.dirname(runFile), 'dist-test');
    constants.outDir.distTest = distTestDir; // the CLI resolves it against the target directory, so an absolute path replaces the target directory
    process.once('exit', () => deleteDir(distTestDir));
  }
}

/**
 * Adds the setup script to the HTML page and the reporter to the runner.
 */
function patchJasmineBrowserRunner() {
  const jbr = requireOfCli('jasmine-browser-runner');
  if (setupScript && checkExists(jbr?.Server?.prototype?.getSupportFiles, 'Server.getSupportFiles() of jasmine-browser-runner', 'All specs of the module run, with the default timeout.')) {
    const OriginalServer = jbr.Server;
    jbr.Server = class extends OriginalServer {
      constructor(options, deps) {
        super({...options, middleware: {...options.middleware, [SETUP_ROUTE]: serveSetupScript}}, deps);
      }

      /**
       * The returned scripts are added to the HTML page using a script-tag by jasmine-browser-runner
       * The added script loads after the boot script of jasmine, see createSetupScript().
       */
      // noinspection JSUnusedGlobalSymbols
      getSupportFiles() {
        return [...super.getSupportFiles(), SETUP_ROUTE + SETUP_FILE];
      }
    };
  }

  if (checkExists(jbr?.Runner, 'Runner of jasmine-browser-runner', 'The results are not shown in the test tree.')) {
    const OriginalRunner = jbr.Runner;
    jbr.Runner = class extends OriginalRunner {
      constructor(options) {
        super({...options, reporters: [...(options.reporters || []), new TeamCityReporter()]});
      }
    };
  }
}

/**
 * Writes a warning if the CLI uses another name for the spec bundle than the IDE debugger expects.
 */
function checkSpecBundleName() {
  const constants = requireOfCli('./scripts/constants.js');
  checkExists(constants?.testBundleName === SPEC_BUNDLE_NAME, `testBundleName '${SPEC_BUNDLE_NAME}' of constants.js`, 'Breakpoints may be missed.');
}

/**
 * Starts Chrome with the debugging port of the IDE and waits for the IDE debugger.
 */
function patchChromeLauncher() {
  const CdpDriver = requireOfCli('./scripts/test-support/CdpDriver.js');
  disableLoadTimeout(CdpDriver);
  if (checkExists(CdpDriver?.launch, 'launch() of CdpDriver.js', 'The specs run without the IDE debugger.')) {
    const originalLaunch = CdpDriver.launch;
    // the later --remote-debugging-port argument replaces the one of the launcher
    CdpDriver.launch = async (options = {}) => {
      const termination = new AbortController();
      const terminate = () => termination.abort();
      process.once('SIGINT', terminate);
      process.once('SIGTERM', terminate);
      try {
        await checkPortAvailable(debugPort);
        const driver = await originalLaunch.call(CdpDriver, {...options, args: [...(options.args || []), `--remote-debugging-port=${debugPort}`]});
        const forwards = debugRemote && isContainer() ? await forwardToChrome(debugPort) : [];
        process.stdout.write(`🐞 ${debuggerWaitingMessage} ${debugPort}\n`);
        await debuggerAttached(termination.signal);
        forwards.forEach(server => server.close()); // open connections remain
        return driver;
      } finally {
        process.off('SIGINT', terminate);
        process.off('SIGTERM', terminate);
      }
    };
  }
}

/**
 * The CLI limits the time to load the page, which elapses while the debugger is paused in code executed while loading, e.g. in a describe().
 * The wait still ends if the navigation fails or Chrome is closed.
 */
function disableLoadTimeout(CdpDriver) {
  if (checkExists(CdpDriver?.prototype?._waitForEvent, '_waitForEvent() of CdpDriver.js', 'The run fails if the debugger is paused for several minutes while the specs are loaded.')) {
    const originalWaitForEvent = CdpDriver.prototype._waitForEvent;
    CdpDriver.prototype._waitForEvent = function(method, timeoutMs, signal) {
      return originalWaitForEvent.call(this, method, MAX_TIMER_DELAY_MS, signal);
    };
  }
}

/**
 * @param {string} module name of a dependency of the CLI or path relative to the directory of the CLI, starting with './'
 * @returns {object|null} the exports of the module, null if it does not exist
 */
function requireOfCli(module) {
  try {
    return require(require.resolve(module, {paths: [cliDir]}));
  } catch (err) {
    if (err.code === 'MODULE_NOT_FOUND') {
      return null;
    }
    throw err;
  }
}

/**
 * Writes a warning if a component to patch does not exist.
 * @param {*} component the component, falsy if it does not exist
 * @param {string} name name of the component for the user
 * @param {string} consequence what does not work without the component
 * @returns {boolean} true if the component exists
 */
function checkExists(component, name, consequence) {
  if (!component) {
    process.stdout.write(`⚠️ This version of the Scout CLI is not fully supported: ${name} not found. ${consequence}\n`);
  }
  return !!component;
}

function deleteDir(dir) {
  try {
    fs.rmSync(dir, {recursive: true, force: true});
  } catch (err) {
    process.stdout.write(`⚠️ Cannot delete ${dir}: ${err.message}\n`);
  }
}

/**
 * @param {AbortSignal} termination aborted if the process is asked to terminate: the CLI closes Chrome only after the launch has completed
 * @returns {Promise<void>} resolved when the IDE debugger has attached (signaled by a line on stdin), after {@link DEBUGGER_TIMEOUT_MS} or on termination
 */
function debuggerAttached(termination) {
  return new Promise(resolve => {
    const done = () => {
      clearTimeout(timeout);
      process.stdin.destroy();
      resolve();
    };
    const timeout = setTimeout(() => {
      process.stdout.write('⚠️ The IDE debugger did not attach, the specs run without it\n');
      done();
    }, DEBUGGER_TIMEOUT_MS);
    process.stdin.once('data', done);
    if (termination.aborted) {
      done();
    } else {
      termination.addEventListener('abort', done, {once: true});
    }
  });
}

/**
 * The port is chosen by the IDE and forwarded from the target before the process starts, so Chrome cannot choose another one.
 * @returns {Promise<void>} resolved if the port is free on this machine, rejected with a message for the user otherwise
 */
function checkPortAvailable(port) {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.once('error', err => reject(err.code === 'EADDRINUSE' ? new Error(`⚠️ The debug port ${port} is in use on ${os.hostname()}. Start debugging again to use another port.`) : err));
    server.listen(port, '127.0.0.1', () => server.close(() => resolve()));
  });
}

/**
 * @returns {boolean} true if running in a Docker or Podman container
 */
function isContainer() {
  return fs.existsSync('/.dockerenv') || fs.existsSync('/run/.containerenv');
}

/**
 * Chrome accepts debugger connections on 127.0.0.1 only, but a published port of a container is forwarded to the network address of the container.
 * Forwards the connections to the given port on the network addresses of the container to Chrome on 127.0.0.1.
 * The connections are not authenticated: the servers must be closed as soon as the IDE debugger is attached.
 * @returns {Promise<net.Server[]>} the listening servers, resolved when listening on all addresses
 */
function forwardToChrome(port) {
  const addresses = Object.values(os.networkInterfaces()).flat()
    .filter(address => !address.internal && address.family === 'IPv4')
    .map(address => address.address);
  return Promise.all(addresses.map(address => new Promise(resolve => {
    const server = net.createServer(socket => {
      const chrome = net.connect(port, '127.0.0.1');
      socket.pipe(chrome).pipe(socket);
      socket.on('error', () => chrome.destroy());
      chrome.on('error', () => socket.destroy());
    });
    server.on('error', err => {
      process.stdout.write(`⚠️ Cannot forward ${address}:${port} to Chrome: ${err.message}\n`);
      resolve(null);
    });
    server.unref(); // does not keep Node running
    server.listen(port, address, () => resolve(server));
  }))).then(servers => servers.filter(server => server));
}

function readRun(file) {
  return file ? JSON.parse(fs.readFileSync(file, 'utf8')) : {};
}

function serveSetupScript(req, res, next) {
  if (req.url !== SETUP_FILE) {
    next();
    return;
  }
  res.writeHead(200, {'Content-Type': 'application/javascript; charset=utf-8'});
  res.end(setupScript);
}

/**
 * @returns {string} the script configuring Jasmine in the browser, empty if there is nothing to configure
 */
function createSetupScript() {
  return (specPaths.length ? createSpecFilterScript() : '') + (debugPort ? createTimeoutScript() : '');
}

function createSpecFilterScript() {
  // boot.js from Jasmine called env.configure(urls.configFromCurrentUrl()). That sets config.specFilter to jasmine's filter, which reads the URL parameters path (one spec path only) or spec (substring of the full name).
  // This script here runs later and calls configure again. The second call overwrites specFilter, so our function, which accepts several paths, wins.
  // Jasmine only calls the filter when it starts running the specs, in env.execute() on window.onload. By then all scripts have run, and every spec is checked against our filter.
  return `(function() {
  const paths = ${JSON.stringify(specPaths)};
  jasmine.getEnv().configure({
    specFilter: spec => {
      const specPath = spec.getPath();
      return paths.some(path => path.length <= specPath.length && path.every((name, i) => name === specPath[i]));
    }
  });
})();
`;
}

/**
 * The timeout of an async spec elapses while the debugger is paused. Timeouts passed to it() or beforeEach() still apply.
 */
function createTimeoutScript() {
  return `jasmine.DEFAULT_TIMEOUT_INTERVAL = ${MAX_TIMER_DELAY_MS};\n`;
}

// noinspection JSUnusedGlobalSymbols
class TeamCityReporter {

  constructor() {
    // descriptions of the running suites, a suite is reported as soon as it contains a reported spec
    this._suites = [];
    this._hasSpecs = false;
  }

  suiteStarted(result) {
    this._suites.push({description: result.description, reported: false});
  }

  suiteDone(result) {
    const failures = result.failedExpectations || [];
    if (failures.length && this._suites.length) {
      // errors of beforeAll or afterAll: reported as a test of the suite, located at the suite
      this._reportSuites();
      reportFailedTest('Suite errors', failures, locationHint(this._descriptions()));
    }
    const suite = this._suites.pop();
    if (!suite) {
      return;
    }
    if (suite.reported) {
      message('testSuiteFinished', {name: suite.description});
    }
  }

  specDone(result) {
    if (result.status === 'excluded') {
      return;
    }
    this._hasSpecs = true;
    this._reportSuites();
    const name = result.description;
    message('testStarted', {name, locationHint: locationHint([...this._descriptions(), name])});
    if (result.status === 'failed') {
      reportFailure(name, result.failedExpectations || []);
    } else if (result.status === 'pending' || result.status === 'notApplicable') {
      message('testIgnored', {name, message: result.pendingReason || result.notApplicableReason || ''});
    }
    message('testFinished', {name, duration: result.duration || 0});
  }

  jasmineDone(result) {
    const failures = result.failedExpectations || [];
    if (failures.length) {
      reportFailedTest('Global errors', failures);
    }
    if (!this._hasSpecs && !failures.some(failure => failure.globalErrorType === 'load')) {
      const text = specPaths.length ? `⚠️ No specs found below ${specPaths.map(path => path.join(' > ')).join(', ')}` : '⚠️ No specs found';
      reportFailedTest('No specs found', [{message: text}], specPaths.length === 1 ? locationHint(specPaths[0]) : undefined);
    }
  }

  _reportSuites() {
    this._suites.forEach((suite, index) => {
      if (!suite.reported) {
        suite.reported = true;
        const names = this._suites.slice(0, index + 1).map(s => s.description);
        message('testSuiteStarted', {name: suite.description, locationHint: locationHint(names)});
      }
    });
  }

  _descriptions() {
    return this._suites.map(suite => suite.description);
  }
}

function reportFailedTest(name, failures, location) {
  message('testStarted', {name, locationHint: location});
  reportFailure(name, failures);
  message('testFinished', {name});
}

function reportFailure(name, failures) {
  const first = failures[0] || {};
  // the stack does not contain the message, the message of the first failure is already part of the test message
  const details = failures.map((failure, index) => (index ? [failure.message, failure.stack] : [failure.stack || failure.message]).filter(Boolean).join('\n')).join('\n\n');
  message('testFailed', {name, message: first.message || '', details});
}

/**
 * @returns {string|undefined} the location of the suite or spec, undefined if the module is unknown
 */
function locationHint(names) {
  return moduleUrl ? `${LOCATION_PROTOCOL}://${JSON.stringify([moduleUrl, ...names])}` : undefined;
}

function message(name, attributes) {
  const attributeText = Object.entries(attributes)
    .filter(([, value]) => value !== undefined)
    .map(([key, value]) => ` ${key}='${teamCityEscape(value)}'`)
    .join('');
  process.stdout.write(`##teamcity[${name}${attributeText}]\n`);
}

const ESCAPES = {'|': '||', '\'': '|\'', '[': '|[', ']': '|]', '\n': '|n', '\r': '|r', '\u0085': '|x', '\u2028': '|l', '\u2029': '|p'};

function teamCityEscape(value) {
  return String(value).replace(/[|'[\]\n\r\u0085\u2028\u2029]/g, c => ESCAPES[c]);
}
