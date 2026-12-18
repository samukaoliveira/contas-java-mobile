"""Importa o build de produção do SNFin-front sem alterar os arquivos originais."""
from pathlib import Path
from shutil import copytree, rmtree
from hashlib import sha256
from subprocess import check_output
import sys

project = Path(__file__).resolve().parents[1]
front = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else project.parent / 'SNFin-front'
dist = front / 'dist/snfin-front'
src = dist / 'browser'
out = project / 'app/src/main/assets/web'
index = (src / 'index.html').read_text()
assert '<base href="/">' in index and '<snfin-root>' in index
revision = check_output(['git', 'rev-parse', 'HEAD'], cwd=front, text=True).strip()
if check_output(['git', 'status', '--porcelain'], cwd=front):
    raise SystemExit('O checkout do Angular tem alterações locais.')
if out.exists():
    rmtree(out)
copytree(src, out)
licenses = (dist / '3rdpartylicenses.txt').read_text()
(out / '3rdpartylicenses.txt').write_text('\n'.join(line.rstrip() for line in licenses.splitlines()) + '\n')
with (project / 'web.sha256').open('w') as manifest:
    print('# samukaoliveira/SNFin-front', revision, file=manifest)
    for f in sorted(out.rglob('*')):
        if f.is_file():
            print(sha256(f.read_bytes()).hexdigest(), '  ', f.relative_to(project).as_posix(), sep='', file=manifest)

# O WebView carrega unicamente scripts empacotados. Substitui o onload inline
# gerado pelo Angular por uma folha de estilos síncrona compatível com a CSP.
index = index.replace(' media="print" onload="this.media=\'all\'"', '')
index = index.replace('</head>', '''<link rel="stylesheet" href="/android.css">
    <script src="/android.js" defer></script>
  </head>''')
(out.parent / 'android.html').write_text(index)
