const { statSync } = require('node:fs');
const { existsSync } = require('node:fs');
const fs = require('fs');
const path = require('path');
const readline = require('readline').createInterface({
    input: process.stdin,
    output: process.stdout,
    prompt: 'your answer: '
})
const mvn = require('maven').create({cwd: '.'});
const child_process = require('child_process');
const { resolve } = require('node:path');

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
        const javacPath = resolve(currentJavaHome, 'bin', 'javac');
        if (isJavac17(javacPath)) {
            process.env.PATH = `${resolve(currentJavaHome, 'bin')}${path.delimiter}${process.env.PATH || ''}`;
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
        const javacPath = resolve(candidate, 'bin', 'javac');
        if (isJavac17(javacPath)) {
            process.env.JAVA_HOME = candidate;
            process.env.PATH = `${resolve(candidate, 'bin')}${path.delimiter}${process.env.PATH || ''}`;
            console.log(`Using JDK 17: JAVA_HOME=${candidate}`);
            return;
        }
    }

    console.warn('Warning: JDK 17 not detected; build will use default java/javac on PATH');
}

ensureJava17();

function cleanTargetDirectory() {
    const targetPath = './target';
    if (existsSync(targetPath)) {
        console.log('Cleaning target directory...');
        try {
            fs.rmSync(targetPath, { recursive: true, force: true });
            console.log('Target directory cleaned successfully!');
        } catch (error) {
            console.warn('Warning: Could not fully clean target directory:', error.message);
            // Спробуємо використати Maven clean як fallback
        }
    }
}

function cleanGWTCache() {
    const gwtCachePath = './gwt-unitCache';
    if (existsSync(gwtCachePath)) {
        console.log('Cleaning GWT unit cache...');
        try {
            fs.rmSync(gwtCachePath, { recursive: true, force: true });
            console.log('GWT cache cleaned successfully!');
        } catch (error) {
            console.warn('Warning: Could not clean GWT cache:', error.message);
        }
    }
}

// [PL_MCP_P1] The in-app MCP server bundle (war/scripts/mcp-server.js, generated) is built before
// every GWT build and devmode, so the Maven resource copy and the devmode server ship it.
function buildMcpServer() {
    require('../mcp/server/build.js').buildMcpServer();
}

// [SP_PLT_02_06] package.json is the only place that names the NW.js version ("<version>-sdk").
const nw_version = require('../package.json').devDependencies.nw.replace(/-sdk$/, '');

const menu="\n1 - check steps      | 2 - run devmode        | 3 - run GWT app\n"
            +"4 - build GWT app    | 5 - get all nw.js bin  | 6 - build from all bin\n"
            +"7 [x32,x64] - (win)* | 8 [x64] - (linux)*     | 9 [x64,arm64] - (macOS)*\n"
            +"10 - run release     | 11 - run release debug | clean - deep clean\n"
            +"   full - full (re)build for all platforms    | 0 - exit \n"
            +"(* - build from bin for windows (win), linux or macOS only)\n";

// [SP_PLT_02_06] Release targets; the official NW.js has no 32-bit Linux build
const targets = [
    { platform: "win", arch: "ia32", label: "Windows 32-bit" },
    { platform: "win", arch: "x64", label: "Windows 64-bit" },
    { platform: "linux", arch: "x64", label: "Linux 64-bit" },
    { platform: "osx", arch: "arm64", label: "macOS ARM64" },
    { platform: "osx", arch: "x64", label: "macOS 64-bit" },
];
const nwName = (t) => `nwjs-v${nw_version}-${t.platform}-${t.arch}`;
const branch = (i) => (i < targets.length - 1 ? "├── " : "└── ");

// Steps: devmode, GWT build, one download per target, one build per target
const FIRST_DOWNLOAD = 2;
const FIRST_BUILD = FIRST_DOWNLOAD + targets.length;

const stepNames = [
    "Devmode (mvn gwt:devmode)",
    "Build GWT web app (mvn clean install)",
    ...targets.map((t, i) => branch(i) + nwName(t) + (t.platform === "linux" ? ".tar.gz" : ".zip")),
    ...targets.map((t, i) => branch(i) + "for " + t.label),
]

const pathsToCheck = [
    './war/circuitjs1/setuplist.txt',
    './target/site/circuitjs1/setuplist.txt',
    ...targets.map((t) => './out/nwjs_cache/' + nwName(t)),
    ...targets.map((t) => `./out/${t.platform}-${t.arch}`),
]

let stateOfSteps = new Array(pathsToCheck.length);
let diffTimes_ms = new Array(pathsToCheck.length); // diff between mtime and current time

function checkSteps(logSteps=true){

    lastStep = -1;
    let lastStepTime = -1;
    let currentTime = new Date();

    function getTimeAgoInfo(time){
        time/=1000;     // milliseconds to seconds
        if (time<60) {return Math.floor(time)+" seconds ago"}
        else if (time<60**2){
            let time_m = Math.floor(time/60);
            let time_s = Math.floor(time-time_m*60);
            return time_m+" min. "+time_s+" sec. ago";
        }
        else if (time<24*(60**2)){
            let time_h = Math.floor(time/60**2);
            let time_m = Math.floor((time-time_h*(60**2))/60);
            let time_s = Math.floor(time-time_h*(60**2)-time_m*60);
            return time_h+" h. "+time_m+" min. "+time_s+" sec. ago";
        }
        else{
            let time_d = Math.floor(time/(24*(60**2)));
            let time_h = Math.floor((time-time_d*24*(60**2))/60**2)
            let time_m = Math.floor((time-time_d*24*(60**2)-time_h*(60**2))/60)
            let time_s = Math.floor(time-time_d*24*(60**2)-time_h*(60**2)-time_m*60);
            return time_d+" d. "+time_h+" h. "+time_m+" min. "+time_s+" sec. ago";
        }
    }

    for (let i = 0; i < pathsToCheck.length; i++) {
        try{
            let statInfo = statSync(pathsToCheck[i]);
            stateOfSteps[i] = true;
            diffTimes_ms[i] = currentTime.getTime()-statInfo.mtime.getTime();
            if (lastStepTime>diffTimes_ms[i] || lastStepTime<0){
                lastStep = i;
                lastStepTime = diffTimes_ms[i];
            }
        }catch{
            stateOfSteps[i] = false;
            diffTimes_ms[i] = null;
        }
    }

    isDownloadComplite = stateOfSteps.slice(FIRST_DOWNLOAD, FIRST_BUILD).every(Boolean);
    isLastBinaryComplite = stateOfSteps.slice(FIRST_BUILD).every(Boolean);

    const completedInfo = "[✔] ";
    const notCompletedInfo = "[✘] ";

    if (logSteps){
        console.log();
        console.log("Check steps:");
    } /*else {
        console.log("Steps rechecked.")
    }*/

    for (let i = 0; i < stepNames.length; i++) {
        let getLastСhangeInfo = (i==lastStep) ? " ◀- LAST" : "";
        let getCompletedStateInfo = (stateOfSteps[i]) ? completedInfo : notCompletedInfo;
        let basicInfo = getCompletedStateInfo+stepNames[i];
        if (logSteps){
            if (stateOfSteps[i])
                console.info(basicInfo+" - "+getTimeAgoInfo(diffTimes_ms[i])+getLastСhangeInfo)
            else
                console.warn(basicInfo)
        }
        if (i==1 || i==FIRST_BUILD-1){
            let isCompleted = (i==1) ? isDownloadComplite : isLastBinaryComplite;
            let getCompletedInfo = (isCompleted) ? completedInfo : notCompletedInfo;
            let basicInfo = (i==1) ?
            getCompletedInfo+"GET NW.JS BINARIES" :
            getCompletedInfo+"BUILD CIRCUITJS1 DESKTOP MOD";
            if (logSteps){
                if (isCompleted) console.info(basicInfo)
                else console.warn(basicInfo);
            }

        }
    }

    if (logSteps) console.log();

}

function runDevmode(){

    buildMcpServer();
    return Promise.all([

        async function(){
        const nwPath = await (await import('nw')).findpath();
        const interval = setInterval(() => {
            fetch("http://127.0.0.1:8888")
            .then(function (response) {
                if (response.status >= 200 && response.status < 300) {
                    clearInterval(interval);
                    child_process.spawn(
                    nwPath,
                    ['./scripts/devmode'],
                    {
                        cwd: ".",
                        detached: true,
                        stdio: 'inherit'
                    }
                ).unref();
                    return console.log(response.status);
                }
            })
            .catch ((error) => {})}
        , 2000);
        }(),

        mvn.execute("gwt:devmode", { 'skipTests': true }).then(() => {
            console.log("Devmode completed successfully!");
            checkSteps(false);
        })

    ])

}

async function runGWT() {
    if (!stateOfSteps[1]) await buildGWT();

    const nwPath = await (await import('nw')).findpath();
    if (!existsSync(nwPath)) {
        throw new Error(`NW.js binary not found: ${nwPath}; run npm rebuild nw`);
    }

    child_process.spawn(
        nwPath,
        ['./target/site'],
        {
            cwd: '.',
            detached: true,
            stdio: 'inherit'
        }
    ).unref();
}

function buildGWT(){
    // Спочатку очищуємо каталоги для забезпечення чистої збірки
    cleanTargetDirectory();
    cleanGWTCache();

    buildMcpServer();
    console.log('Starting GWT build with full cleanup...');
    return Promise.all([
        mvn.execute(['clean', 'install'], { 'skipTests': true }).then(() => {
            console.log("GWT app completed successfully!");
            checkSteps(false);
        })
    ])
}

async function runNwBuilder(options){
    const nwbuild = (await import("nw-builder")).default;
    try {
        await nwbuild(options);
    } catch (err) {
        // nw-builder uses an incomplete download again on the next run
        console.error(`If a download was interrupted, delete out/nwjs_cache/nwjs-v${nw_version}-${options.platform}-${options.arch}.*`
            + ` and out/nwjs_cache/shasum/${nw_version}.txt, then try again.`);
        throw err;
    }
}

async function getBin(platform, arch){

    console.log("NW.js download for "+platform+" "+arch+" has started. Please wait...");
    await runNwBuilder({
        mode: "get",
        version: nw_version,
        platform: platform,
        arch: arch,
        flavor: "normal",
        cacheDir: "./out/nwjs_cache",
        srcDir: "target/site",
        glob: false
    });
    console.log("Download for "+platform+" "+arch+" has been completed!");

}

// Downloads the NW.js binaries too when they are not in the cache.
async function buildRelease(platform, arch){
    console.log("Building release for "+platform+" "+arch+" has started");
    //let archiveType = (platform == "linux") ? "tgz" : "zip";
    let iconPath;
    switch (platform){
        case "win": iconPath = "./scripts/icons/icon.ico"; break;
        case "osx": iconPath = "./scripts/icons/app.icns"; break;
    }
    const outDir = "./out/"+platform+"-"+arch+"/CircuitJS1 Desktop Mod";
    await runNwBuilder({
        mode: "build",
        version: nw_version,
        platform: platform,
        arch: arch,
        flavor: "normal",
        cacheDir: "./out/nwjs_cache",
        srcDir: "target/site",
        outDir: outDir,
        glob: false,
        //zip: archiveType,    // the archiver in my system is better
        app: { icon: iconPath }
    });
    if (platform == "linux") writeDesktopFile(outDir);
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

function getAllBins(){
    // TODO: Make archive checker
    return Promise.all([
//        getBin('win', 'ia32'),
//        getBin('win', 'x64'),
        getBin('linux', 'x64'),
//        getBin('osx', 'x64'),
//        getBin('osx', 'arm64')
    ]).then(()=>{checkSteps(false);});
}

async function buildAll(){
    console.log('Starting buildAll with forced GWT rebuild...');
    await buildGWT();
    return await Promise.all([
//        buildRelease('win', 'ia32'),
//        buildRelease('win', 'x64'),
        buildRelease('linux', 'x64'),
//        buildRelease('osx', 'x64'),
//        buildRelease('osx', 'arm64')
    ]).then(()=>{checkSteps(false);});
}

async function platformBuild(platform,arch1,arch2){
    if (!stateOfSteps[1]) await buildGWT();
    await buildRelease(platform,arch1);
    if (arch2!==undefined) await buildRelease(platform,arch2);
    checkSteps(false);
}

async function fullBuild(){
    console.log('Starting full rebuild with complete cleanup...');
    await buildAll();   // buildGWT cleans target and the GWT cache first
}

// Функція для повного очищення всіх артефактів збірки
function deepClean() {
    console.log('Performing deep clean...');

    // Очищуємо target
    cleanTargetDirectory();

    // Очищуємо GWT кеш
    cleanGWTCache();

    // Очищуємо out каталог
    const outPath = './out';
    if (existsSync(outPath)) {
        console.log('Cleaning out directory...');
        try {
            fs.rmSync(outPath, { recursive: true, force: true });
            console.log('Out directory cleaned successfully!');
        } catch (error) {
            console.warn('Warning: Could not clean out directory:', error.message);
        }
    }

    console.log('Deep clean completed!');
}

function runMenu(){

    console.log(menu);
    readline.prompt();

    readline.on('line', (line) => {
    (async function(){
        switch (line.trim()) {
            default: break;
            //case 'clear': ​console.clear(); break;
            case '0': readline.close();
            case '1': checkSteps(); break;
            case '2': await runDevmode(); break;
            case '3': await runGWT(); break;
            case '4': await buildGWT(); break;
            case '5': await getAllBins(); break;
            case '6': await buildAll(); break;
            case '7':
            case '7 x32 x64':
            case '7 x32,x64':
            case '7 [x32,x64]':
                console.log("RUN BUILD FOR WINDOWS X32 AND X64");
                await platformBuild('win','ia32','x64');
                break;
            case '7 x32':
            case '7 [x32]':
                console.log("RUN BUILD FOR WINDOWS X32");
                await platformBuild('win','ia32');
                break;
            case '7 x64':
            case '7 [x64]':
                console.log("RUN BUILD FOR WINDOWS X64");
                await platformBuild('win','x64');
                break;
            case '8':
            case '8 x64':
            case '8 [x64]':
                console.log("RUN BUILD FOR LINUX X64");
                await platformBuild('linux','x64');
                break;
            case '9':
            case '9 x64 arm64':
            case '9 x64,arm64':
            case '9 [x64,arm64]':
                console.log("RUN BUILD FOR MAC OS X64 AND ARM64");
                await platformBuild('osx','x64','arm64');
                break;
            case '9 x64':
            case '9 [x64]':
                console.log("RUN BUILD FOR MAC OS X64");
                await platformBuild('osx','x64');
                break;
            case '9 arm64':
            case '9 [arm64]':
                console.log("RUN BUILD FOR MAC OS ARM64");
                await platformBuild('osx','arm64');
                break;
            case '10':
            case '10 release':
                console.log("RUN RELEASE VERSION");
                await runRelease();
                break;
            case '11':
            case '11 release':
            case '11 debug':
                console.log("RUN RELEASE DEBUG VERSION");
                await runReleaseDebug();
                break;
            case 'clean': deepClean(); break;
            case 'full': await fullBuild();
        }})()
    .catch((err)=>{console.error(err);})
    .then(()=>{
        console.log(menu);
        readline.prompt();
    })
    }).on('close', () => {
        console.log('\nHave a great day!\n');
        process.exit(0);
    });

}

(async function(){
    checkSteps(false);
    switch (process.argv[2]){
        default:
        case undefined: checkSteps(); runMenu(); break;
        case "--checksteps": checkSteps(); process.exit(0);
        case "--devmode": await runDevmode(); process.exit(0);
        case "--buildgwt": await buildGWT(); process.exit(0);
        case "--rungwt": await runGWT(); process.exit(0);
        case "--buildall": await buildAll(); process.exit(0);
        case "--fullrebuild": await fullBuild(); process.exit(0);
        case "--clean": deepClean(); process.exit(0);
    }
})()

async function runRelease() {
    const executablePath = './out/linux-x64/CircuitJS1 Desktop Mod/CircuitSimulator';

    if (!existsSync(executablePath)) {
        console.error(`Error: Release executable not found at: ${executablePath}`);
        console.error('Please build the release version first using option 6 or 8');
        return;
    }

    console.log("Starting release version...");
    child_process.spawn(
        executablePath,
        [],
        {
            cwd: '.',
            detached: true,
            stdio: 'inherit'
        }
    ).unref();
}

async function runReleaseDebug() {
    const executablePath = './out/linux-x64/CircuitJS1 Desktop Mod/CircuitSimulator';

    if (!existsSync(executablePath)) {
        console.error(`Error: Release executable not found at: ${executablePath}`);
        console.error('Please build the release version first using option 6 or 8');
        return;
    }

    console.log("Starting release version with debug logging...");
    child_process.spawn(
        executablePath,
        ['--enable-logging', '--v=1', '--log-level=0'],
        {
            cwd: '.',
            detached: true,
            stdio: 'inherit'
        }
    ).unref();
}
