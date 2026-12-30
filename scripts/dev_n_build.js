// Build, run and package script of CircuitJS1 Desktop Mod.
// [SP_PLT_02_07] [SP_DSH_02_10] Three build variants: the web application (target/site), the
// Linux x64 desktop package on NW.js (out/linux-x64) and the Linux x64 packages of the Tauri
// shell (out/linux-x64-core). Run bare for a menu, or with a flag (see the end).
const fs = require('node:fs');
const path = require('node:path');
const child_process = require('node:child_process');

function ensureJava17() {
    function isJavac17(javacPath) {
        try {
            const result = child_process.spawnSync(javacPath, ['-version'], { encoding: 'utf8' });
            const out = `${result.stdout || ''}${result.stderr || ''}`;
            return /^javac\s+17(\.|\s|$)/m.test(out);
        } catch {
            return false;
        }
    }

    const currentJavaHome = process.env.JAVA_HOME;
    if (currentJavaHome) {
        const javacPath = path.resolve(currentJavaHome, 'bin', 'javac');
        if (isJavac17(javacPath)) {
            process.env.PATH = `${path.resolve(currentJavaHome, 'bin')}${path.delimiter}${process.env.PATH || ''}`;
            return;
        }
    }

    const candidates = [
        process.env.CIRCUITJS1_JAVA_HOME,
        '/usr/lib/jvm/java-17-openjdk',
        '/usr/lib/jvm/java-17-openjdk-amd64',
        '/usr/lib/jvm/java-17',
    ].filter(Boolean);

    for (const candidate of candidates) {
        const javacPath = path.resolve(candidate, 'bin', 'javac');
        if (isJavac17(javacPath)) {
            process.env.JAVA_HOME = candidate;
            process.env.PATH = `${path.resolve(candidate, 'bin')}${path.delimiter}${process.env.PATH || ''}`;
            console.log(`Using JDK 17: JAVA_HOME=${candidate}`);
            return;
        }
    }

    console.warn('Warning: JDK 17 not detected; build will use default java/javac on PATH');
}

ensureJava17();

// [SP_PLT_02_06] package.json is the only place that names the NW.js version ("<version>-sdk").
const nw_version = require('../package.json').devDependencies.nw.replace(/-sdk$/, '');

// [SP_PLT_02_06] The only desktop target. A new one is one more packageRelease() call
// with its platform and architecture.
const PLATFORM = 'linux';
const ARCH = 'x64';

const SITE_DIR = './target/site';
const CACHE_DIR = './out/nwjs_cache';
const OUT_DIR = `./out/${PLATFORM}-${ARCH}/CircuitJS1 Desktop Mod`;
const EXECUTABLE = `${OUT_DIR}/CircuitSimulator`;

// [SP_DSH_02_10] The packages of the Tauri shell: two system packages and one plain archive.
// The application version comes from the manifest of the web variant, as in tauri.conf.json.
const CORE_NAME = 'circuitjs1-desktop';
const CORE_VERSION = require('../war/package.json').version;
const CORE_OUT_DIR = `./out/${PLATFORM}-${ARCH}-core`;
const CORE_ARCHIVE_FOLDER = `${CORE_NAME}-${CORE_VERSION}-${PLATFORM}-${ARCH}`;
const CORE_PACKAGES = {
    deb: `${CORE_OUT_DIR}/${CORE_NAME}_${CORE_VERSION}_amd64.deb`,
    rpm: `${CORE_OUT_DIR}/${CORE_NAME}-${CORE_VERSION}-1.x86_64.rpm`,
    archive: `${CORE_OUT_DIR}/${CORE_ARCHIVE_FOLDER}.tar.gz`,
};

const menu = "\n1 - check steps    | 2 - run devmode       | 3 - run web app in NW.js\n"
            + "4 - build web app  | 5 - package Linux x64 | 6 - build web app + package\n"
            + "7 - run package    | 8 - run package with debug logging\n"
            + "9 - run web app in the Tauri shell (debug build)\n"
            + "10 - package the Tauri shell (deb, rpm, archive) | 11 - build web app + package the Tauri shell\n"
            + "full - delete target/, build and package   | clean - delete target/ and out/\n"
            + "0 - exit\n";

// What each step leaves behind; its modification time says when the step ran last
const steps = [
    { name: "Devmode (mvn gwt:devmode)", path: './war/circuitjs1/circuitjs1.nocache.js' },
    { name: "Web application (target/site)", path: `${SITE_DIR}/circuitjs1/circuitjs1.nocache.js` },
    { name: `NW.js ${nw_version} runtime (out/nwjs_cache)`, path: `${CACHE_DIR}/nwjs-v${nw_version}-${PLATFORM}-${ARCH}` },
    { name: `Desktop package (out/${PLATFORM}-${ARCH})`, path: EXECUTABLE },
    { name: "Tauri shell, debug build (src-tauri/target/debug)", path: './src-tauri/target/debug/circuitjs1-desktop' },
    { name: `Tauri shell packages (out/${PLATFORM}-${ARCH}-core)`, path: CORE_PACKAGES.archive },
];

function timeAgo(ms) {
    const s = Math.floor(ms / 1000);
    const parts = [[Math.floor(s / 86400), "d."], [Math.floor(s / 3600) % 24, "h."], [Math.floor(s / 60) % 60, "min."]];
    const shown = parts.slice(parts.findIndex(([n]) => n > 0)).filter(() => s >= 60);
    return [...shown.map(([n, unit]) => n + " " + unit), (s % 60) + " sec. ago"].join(" ");
}

function checkSteps() {
    const now = Date.now();
    const ages = steps.map((step) => {
        try { return now - fs.statSync(step.path).mtime.getTime(); } catch { return null; }
    });
    const done = ages.filter((age) => age !== null);
    const last = done.length ? ages.indexOf(Math.min(...done)) : -1;

    console.log("\nCheck steps:");
    steps.forEach((step, i) => {
        if (ages[i] === null) console.warn("[✘] " + step.name);
        else console.info("[✔] " + step.name + " - " + timeAgo(ages[i]) + (i === last ? " ◀- LAST" : ""));
    });
    console.log();
}

// Both halves of the web variant: the compiled module and the static files.
const isSiteBuilt = () => fs.existsSync(steps[1].path) && fs.existsSync(`${SITE_DIR}/circuitjs.html`);

function removeDir(dir) {
    if (!fs.existsSync(dir)) return;
    console.log(`Deleting ${dir} ...`);
    fs.rmSync(dir, { recursive: true, force: true });
}

// Runs Maven with its output in this terminal; rejects when it fails.
function runMaven(args) {
    return new Promise((resolve, reject) => {
        const mvn = child_process.spawn('mvn', args, { stdio: 'inherit' });
        mvn.on('error', (err) => reject(new Error(`Maven did not start: ${err.message}`)));
        mvn.on('close', (code) => {
            if (code === 0) resolve();
            else reject(new Error(`mvn ${args.join(' ')} failed with exit code ${code}`));
        });
    });
}

// [PL_MCP_P1] The in-app MCP server bundle (war/scripts/mcp-server.js, generated) is built before
// every GWT build and devmode, so the Maven resource copy and the devmode server ship it.
// [PL_DSH_P8] The catalogue files of the native core (src-tauri/catalogue/) are written from the
// same sources in the same step, so the two servers cannot drift apart between builds.
async function buildMcpServer() {
    require('../mcp/server/build.js').buildMcpServer();
    const written = await require('../mcp/server/tools/dump-catalogue.js').writeCatalogue();
    if (written.length) console.log(`MCP catalogue of the native core: wrote ${written.join(', ')}`);
}

async function findNw() {
    const nwPath = await (await import('nw')).findpath();
    if (!fs.existsSync(nwPath)) {
        throw new Error(`NW.js binary not found: ${nwPath}; run npm rebuild nw`);
    }
    return nwPath;
}

function startDetached(command, args) {
    child_process.spawn(command, args, { cwd: '.', detached: true, stdio: 'inherit' }).unref();
}

// [SP_PLT_02_07] gwt:devmode serves war/ on port 8888; the NW.js SDK opens it once it answers.
async function runDevmode() {
    await buildMcpServer();
    const nwPath = await findNw();
    const interval = setInterval(() => {
        fetch("http://127.0.0.1:8888")
            .then((response) => {
                if (response.ok) {
                    clearInterval(interval);
                    startDetached(nwPath, ['./scripts/devmode']);
                }
            })
            .catch(() => {});
    }, 2000);
    try {
        await runMaven(['gwt:devmode']);
    } finally {
        clearInterval(interval);
    }
}

async function runGWT() {
    if (!isSiteBuilt()) await buildGWT();
    startDetached(await findNw(), [SITE_DIR]);
}

// [SP_DSH_02_10] The native core (src-tauri/). A build puts the files of target/site inside the
// program, so a changed page needs the build again.
const CORE_DEBUG_BINARY = 'src-tauri/target/debug/circuitjs1-desktop';
const CORE_RELEASE_BINARY = 'src-tauri/target/release/circuitjs1-desktop';
const CORE_BUNDLE_DIR = 'src-tauri/target/release/bundle';

function runTool(command, args) {
    return new Promise((resolve, reject) => {
        const tool = child_process.spawn(command, args, { stdio: 'inherit' });
        tool.on('error', (err) => reject(new Error(`${command} did not start: ${err.message}`)));
        tool.on('close', (code) => (code === 0 ? resolve() : reject(new Error(`${command} ${args.join(' ')} ended with code ${code}`))));
    });
}

// The script of the page that the GWT compile named: a compile of changed sources gives it a new name.
function pageScriptName() {
    const scripts = fs.readdirSync(`${SITE_DIR}/circuitjs1`).filter((name) => name.endsWith('.cache.js'));
    if (scripts.length !== 1) throw new Error(`${SITE_DIR}/circuitjs1 holds ${scripts.length} compiled scripts; one is expected (npm run buildgwt)`);
    return scripts[0];
}

// Whether the program holds the page of target/site: the program names every file of its
// page, so the name of the compiled script tells one build of the page from another.
const coreHoldsThePage = (binary) => fs.readFileSync(binary).includes(pageScriptName());

// [SP_DSH_02_10] "The page inside the program". The build is given the page it has to hold: a
// build that compiled nothing after a change of the page is told so and runs once more. (A
// debug build once kept the page of the build before; the check makes that order harmless.)
async function buildCore(binary, args) {
    if (!isSiteBuilt()) await buildGWT();
    await runTool('npx', ['tauri', 'build', ...args, '--ci']);
    if (coreHoldsThePage(binary)) return;
    console.warn(`${binary} does not hold the page of ${SITE_DIR}; the build runs again`);
    const now = new Date();
    fs.utimesSync('src-tauri/build.rs', now, now);
    await runTool('npx', ['tauri', 'build', ...args, '--ci']);
    if (!coreHoldsThePage(binary)) throw new Error(`${binary} does not hold the page of ${SITE_DIR} after a second build`);
}

const buildCoreDebug = () => buildCore(CORE_DEBUG_BINARY, ['--debug', '--no-bundle']);

// Arguments after the flag go to the program: a link or a file to open.
async function runCore() {
    await buildCoreDebug();
    startDetached(CORE_DEBUG_BINARY, process.argv.slice(3));
}

// The one package of a kind that the bundle step left in its folder.
function bundledPackage(kind) {
    const dir = `${CORE_BUNDLE_DIR}/${kind}`;
    const found = fs.existsSync(dir) ? fs.readdirSync(dir).filter((name) => name.endsWith(`.${kind}`)) : [];
    if (found.length !== 1) throw new Error(`${dir} holds ${found.length} .${kind} packages; one is expected`);
    return `${dir}/${found[0]}`;
}

// [SP_DSH_02_10] The plain archive: the program, the start script of SP_DSH_02_09 under the
// program's name, a menu entry that works from any folder (as SP_PLT_02_06) and the icon.
async function writeCoreArchive(dir) {
    const stage = `${dir}/stage`;
    const folder = `${stage}/${CORE_ARCHIVE_FOLDER}`;
    removeDir(stage);
    fs.mkdirSync(`${folder}/bin`, { recursive: true });
    fs.copyFileSync(CORE_RELEASE_BINARY, `${folder}/bin/${CORE_NAME}`);
    fs.chmodSync(`${folder}/bin/${CORE_NAME}`, 0o755);
    fs.copyFileSync('scripts/core/start.sh', `${folder}/${CORE_NAME}`);
    fs.chmodSync(`${folder}/${CORE_NAME}`, 0o755);
    fs.copyFileSync('src-tauri/icons/256x256.png', `${folder}/${CORE_NAME}.png`);
    fs.writeFileSync(`${folder}/${CORE_NAME}.desktop`, [
        '[Desktop Entry]',
        'Type=Application',
        'Version=1.5',
        'Name=CircuitJS1 Desktop Mod',
        'Categories=Education;',
        // the icon is named, as in the system packages: an entry cannot point at a file beside
        // itself, so the icon shows once its file, which lies in the folder, is installed
        `Icon=${CORE_NAME}`,
        'Terminal=false',
        // %k is the path of this file: the start script lies beside it
        String.raw`Exec=sh -c "\\"\\$(dirname \\"\\$1\\")\\"/` + CORE_NAME + String.raw`" x %k`,
        ''
    ].join('\n'));
    fs.chmodSync(`${folder}/${CORE_NAME}.desktop`, 0o755);
    // names sorted, no owner of this machine (options of GNU tar)
    await runTool('tar', ['--sort=name', '--owner=0', '--group=0', '--numeric-owner', '-czf', `${dir}/${path.basename(CORE_PACKAGES.archive)}`, '-C', stage, CORE_ARCHIVE_FOLDER]);
    removeDir(stage);
}

// [SP_DSH_02_10] The Tauri variant: packages target/site as it is — two system packages and
// one plain archive in out/linux-x64-core. A failed step rejects, so no later step starts.
async function packageCore() {
    console.log(`Packaging the Tauri shell for ${PLATFORM} ${ARCH} has started`);
    removeDir(CORE_BUNDLE_DIR);
    await buildCore(CORE_RELEASE_BINARY, ['--bundles', 'deb,rpm']);
    const bundled = { deb: bundledPackage('deb'), rpm: bundledPackage('rpm') };
    // The three files are made in a folder beside the output folder and take its place only
    // when all of them exist: a run that fails leaves the files of the run before.
    const fresh = `${CORE_OUT_DIR}.new`;
    removeDir(fresh);
    try {
        fs.mkdirSync(fresh, { recursive: true });
        fs.copyFileSync(bundled.deb, `${fresh}/${path.basename(CORE_PACKAGES.deb)}`);
        fs.copyFileSync(bundled.rpm, `${fresh}/${path.basename(CORE_PACKAGES.rpm)}`);
        await writeCoreArchive(fresh);
    } catch (err) {
        removeDir(fresh);
        throw err;
    }
    removeDir(CORE_OUT_DIR);
    fs.renameSync(fresh, CORE_OUT_DIR);
    for (const file of Object.values(CORE_PACKAGES)) {
        console.log(`${file} - ${(fs.statSync(file).size / 1048576).toFixed(2)} MiB`);
    }
    console.log("Packages of the Tauri shell are ready in " + CORE_OUT_DIR);
}

async function buildCoreAll() {
    await buildGWT();
    await packageCore();
}

// [SP_PLT_02_07] The web variant. A compile of changed sources gives its script a new name,
// so the old output is deleted first.
async function buildGWT() {
    removeDir(SITE_DIR);
    await buildMcpServer();
    await runMaven(['prepare-package', '-DskipTests']);
    console.log("Web application is ready in " + SITE_DIR);
}

// [SP_PLT_02_06] Packages target/site as it is; downloads the NW.js runtime when it is not in the cache.
async function packageRelease() {
    if (!isSiteBuilt()) await buildGWT();
    console.log(`Packaging for ${PLATFORM} ${ARCH} has started`);
    const nwbuild = (await import("nw-builder")).default;
    try {
        await nwbuild({
            mode: "build",
            version: nw_version,
            platform: PLATFORM,
            arch: ARCH,
            flavor: "normal",
            cacheDir: CACHE_DIR,
            srcDir: SITE_DIR,
            outDir: OUT_DIR,
            glob: false,
            app: {}
        });
    } catch (err) {
        // nw-builder uses an incomplete download again on the next run
        console.error(`If a download was interrupted, delete ${CACHE_DIR}/nwjs-v${nw_version}-${PLATFORM}-${ARCH}.*`
            + ` and ${CACHE_DIR}/shasum/${nw_version}.txt, then try again.`);
        throw err;
    }
    writeDesktopFile(OUT_DIR);
    console.log("Desktop package is ready in " + OUT_DIR);
}

// [SP_PLT_02_06] nw-builder writes Exec, Path and Icon as absolute paths of this machine.
// This entry works in any folder: %k is the path of the .desktop file itself.
function writeDesktopFile(outDir){
    fs.writeFileSync(outDir+"/CircuitSimulator.desktop", [
        '[Desktop Entry]',
        'Type=Application',
        'Version=1.5',
        'Name=CircuitSimulator',
        'Icon=system-run',
        String.raw`Exec=bash -c "\\"\\$(dirname \\"\\$1\\")\\"/CircuitSimulator" x %k`,
        ''
    ].join('\n'));
}

async function buildAll() {
    await buildGWT();
    await packageRelease();
}

async function fullBuild() {
    removeDir('./target');
    await buildAll();
}

// Deletes every build output, the downloaded NW.js runtime included.
function deepClean() {
    removeDir('./target');
    removeDir('./out');
    console.log('Clean completed!');
}

function runRelease(args = []) {
    if (!fs.existsSync(EXECUTABLE)) {
        console.error(`Error: the packaged application is not found at: ${EXECUTABLE}`);
        console.error('Package it first: menu item 5 or 6, or npm run build');
        return;
    }
    startDetached(EXECUTABLE, args);
}

function runMenu() {
    const readline = require('node:readline').createInterface({
        input: process.stdin,
        output: process.stdout,
        prompt: 'your answer: '
    });

    console.log(menu);
    readline.prompt();

    readline.on('line', (line) => {
        (async function () {
            switch (line.trim()) {
                default: break;
                case '0': readline.close(); break;
                case '1': checkSteps(); break;
                case '2': await runDevmode(); break;
                case '3': await runGWT(); break;
                case '4': await buildGWT(); break;
                case '5': await packageRelease(); break;
                case '6': await buildAll(); break;
                case '7': runRelease(); break;
                case '8': runRelease(['--enable-logging', '--v=1', '--log-level=0']); break;
                case '9': await runCore(); break;
                case '10': await packageCore(); break;
                case '11': await buildCoreAll(); break;
                case 'clean': deepClean(); break;
                case 'full': await fullBuild(); break;
            }
        })()
            .catch((err) => { console.error(err); })
            .then(() => {
                console.log(menu);
                readline.prompt();
            });
    }).on('close', () => {
        console.log('\nHave a great day!\n');
        process.exit(0);
    });
}

const commands = {
    '--checksteps': checkSteps,
    '--devmode': runDevmode,
    '--buildgwt': buildGWT,
    '--rungwt': runGWT,
    '--runcore': runCore,
    '--buildcoredebug': buildCoreDebug,
    '--packagecore': packageCore,
    '--buildcore': buildCoreAll,
    '--package': packageRelease,
    '--buildall': buildAll,
    '--fullrebuild': fullBuild,
    '--clean': deepClean,
};

(async function () {
    const command = commands[process.argv[2]];
    if (!command) {
        checkSteps();
        runMenu();
        return;
    }
    try {
        await command();
        process.exit(0);
    } catch (err) {
        // [SP_PLT_02_07] A failed step ends the npm script with a non-zero exit code
        console.error(err.message || err);
        process.exit(1);
    }
})();
