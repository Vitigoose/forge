from pathlib import Path, PurePosixPath
from shutil import copyfileobj
import subprocess
import tarfile
from zipfile import ZipFile, ZIP_DEFLATED, ZIP_STORED

here = Path(__file__).resolve().parent
repo = here.parents[1]
target = repo / 'downloads' / 'Forge-Rogue-Commander-ES-Windows-x64.zip'
runtime = repo / 'temurin.zip'
jar, = (repo / 'forge-gui-desktop/target').glob('*-jar-with-dependencies.jar')
root = PurePosixPath('Forge-Rogue-Commander-ES')
commit = subprocess.check_output(['git', '-C', repo, 'rev-parse', 'HEAD^'], text=True).strip()
cards_temp = here / 'cardsfolder.zip'
launcher = '\r\n'.join((
    '@echo off',
    'setlocal',
    'pushd "%~dp0" || exit /b 1',
    f'runtime\\bin\\java.exe -Xmx4096m --add-opens java.base/java.util=ALL-UNNAMED --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.text=ALL-UNNAMED -Dio.netty.tryReflectionSetAccessible=true -Dfile.encoding=UTF-8 -jar "{jar.name}"',
    'set "forge_result=%ERRORLEVEL%"',
    'if not "%forge_result%"=="0" pause',
    'popd',
    'exit /b %forge_result%',
    '',
))

with ZipFile(target, 'w', ZIP_DEFLATED, compresslevel=3) as output:
    output.writestr(str(root / 'Abrir Forge.cmd'), launcher)
    output.writestr(str(root / 'forge.profile.properties'), 'userDir=./datos/\ncacheDir=./datos/cache/\n')
    output.writestr(str(root / 'datos/preferences/forge.preferences'), 'UI_LANGUAGE=es-ES\n')
    output.writestr(str(root / 'VERSION-PRUEBA.txt'), f'Rogue Commander en español\nCommit: {commit}\n')
    output.write(repo / 'LICENSE', str(root / 'LICENSE.txt'))
    output.write(jar, str(root / jar.name), compress_type=ZIP_STORED)
    with ZipFile(runtime) as source:
        for entry in source.infolist():
            if not entry.is_dir():
                relative = PurePosixPath(*PurePosixPath(entry.filename).parts[1:])
                with source.open(entry) as data, output.open(str(root / 'runtime' / relative), 'w') as dest:
                    copyfileobj(data, dest)

    proc = subprocess.Popen(['git', '-C', repo, 'archive', 'HEAD', 'forge-gui/res'], stdout=subprocess.PIPE)
    with tarfile.open(fileobj=proc.stdout, mode='r|') as resources, ZipFile(cards_temp, 'w', ZIP_DEFLATED, compresslevel=1) as cards:
        for entry in resources:
            if not entry.isfile() or entry.name.endswith('.xcf'):
                continue
            relative = PurePosixPath(*PurePosixPath(entry.name).parts[1:])
            with resources.extractfile(entry) as data:
                if relative.parts[1] == 'cardsfolder' and relative.suffix == '.txt':
                    with cards.open(str(PurePosixPath(*relative.parts[2:])), 'w') as dest:
                        copyfileobj(data, dest)
                elif relative.parts[1] != 'cardsfolder':
                    with output.open(str(root / relative), 'w') as dest:
                        copyfileobj(data, dest)
    if proc.wait():
        raise RuntimeError('git archive failed')
    output.write(cards_temp, str(root / 'res/cardsfolder/cardsfolder.zip'), compress_type=ZIP_STORED)
cards_temp.unlink()

with ZipFile(target) as output:
    assert output.testzip() is None
    with output.open(str(root / 'runtime/bin/java.exe')) as java:
        assert java.read(2) == b'MZ'
    assert b'OS_ARCH="x86_64"' in output.read(str(root / 'runtime/release'))
    strings = output.read(str(root / 'res/languages/es-ES.properties')).decode()
    assert 'lblRogueContinueRun=Continuar aventura' in strings
    assert 'rogue.event.AMBUSH.title=¡Emboscada!' in strings
    assert 'rogue.story.MEETING_TEFERI.title=El encuentro con Teferi' in strings
    assert str(root / 'res/cardsfolder/cardsfolder.zip') in output.namelist()
print(target)
