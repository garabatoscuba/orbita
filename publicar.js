// Publica en GitHub lo último de Órbita, para que la app del teléfono y la tableta se actualice sola.
// Uso: node publicar.js <laboratorio.html> [--sin-subir]
//  1. Prepara la página (android/preparar.js: solo el mapa, como Orbita.exe, con «Acerca de»).
//  2. Si cambió, la deja en descargas/orbita.html con una versión nueva: la app la baja y la pone sin reinstalar.
//  3. Si cambió el código de la app (android/), arma Orbita.apk con una versión nueva: la app la baja y Android pide
//     confirmar. Si solo cambió el mapa, la app no se vuelve a armar.
//  4. Escribe descargas/version.json (lo que mira la app), hace el commit y lo sube a GitHub.
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const { spawnSync } = require('child_process');

const RAIZ = __dirname;
const DESC = path.join(RAIZ, 'descargas');
const AND = path.join(RAIZ, 'android');
const lab = process.argv[2];
const subir = !process.argv.includes('--sin-subir');
if (!lab || !fs.existsSync(lab)) {
  console.error('Uso: node publicar.js <laboratorio.html> [--sin-subir]');
  process.exit(1);
}

function corre(cmd, args, extra) {
  const r = spawnSync(cmd, args, Object.assign({ cwd: RAIZ, stdio: 'inherit' }, extra || {}));
  if (r.status !== 0) throw new Error(cmd + ' ' + args.join(' ') + ' falló');
}
const sha = (b) => crypto.createHash('sha256').update(b).digest('hex');
const dos = (n) => String(n).padStart(2, '0');

const ahora = new Date();
const dia = `${ahora.getFullYear()}.${dos(ahora.getMonth() + 1)}.${dos(ahora.getDate())}`;
const fecha = `${ahora.getFullYear()}-${dos(ahora.getMonth() + 1)}-${dos(ahora.getDate())}T${dos(ahora.getHours())}:${dos(ahora.getMinutes())}`;
const numero = Number(String(ahora.getFullYear()).slice(2) + dos(ahora.getMonth() + 1) + dos(ahora.getDate()) +
  dos(ahora.getHours()) + dos(ahora.getMinutes()));

// 0. Al día con GitHub, si la rama ya está allí
if (subir && spawnSync('git', ['rev-parse', '--abbrev-ref', '@{u}'], { cwd: RAIZ }).status === 0) {
  corre('git', ['pull', '--ff-only']);
}

fs.mkdirSync(DESC, { recursive: true });
const vRuta = path.join(DESC, 'version.json');
const v = fs.existsSync(vRuta) ? JSON.parse(fs.readFileSync(vRuta, 'utf8')) : {};
const nuevo = [];

// 1 y 2. La página
const obra = path.join(RAIZ, '.obra');
fs.mkdirSync(obra, { recursive: true });
const pagina = path.join(obra, 'orbita.html');
corre(process.execPath, [path.join(AND, 'preparar.js'), path.resolve(lab), pagina]);
const bytes = fs.readFileSync(pagina);
if (sha(bytes) !== v.paginaSha) {
  fs.writeFileSync(path.join(DESC, 'orbita.html'), bytes);
  v.pagina = Math.max(numero, (v.pagina || 0) + 1);
  v.paginaFecha = fecha;
  v.paginaSha = sha(bytes);
  nuevo.push('mapa');
}

// 3. La app, si cambió su código (los finales de línea no cuentan)
function lista(d) {
  return fs.readdirSync(d, { withFileTypes: true }).flatMap((e) => {
    const r = path.join(d, e.name);
    return e.isDirectory() ? lista(r) : [r];
  });
}
const fuentes = ['AndroidManifest.xml', 'hacer.sh'].map((f) => path.join(AND, f))
  .concat(lista(path.join(AND, 'src')), lista(path.join(AND, 'res')))
  .sort();
const huella = sha(Buffer.concat(fuentes.map((f) => {
  let b = fs.readFileSync(f);
  if (!/\.png$/i.test(f)) b = Buffer.from(b.toString('utf8').replace(/\r\n/g, '\n'));
  return Buffer.concat([Buffer.from(path.relative(AND, f).replace(/\\/g, '/') + '\n'), b]);
})));
const apk = path.join(DESC, 'Orbita.apk');
if (huella !== v.fuenteSha || !fs.existsSync(apk)) {
  const VC = 30000000 + Math.floor((Date.now() - Date.UTC(2026, 0, 1)) / 60000);
  corre('bash', [path.join(AND, 'hacer.sh'), pagina, apk], {
    env: Object.assign({}, process.env, {
      VC: String(VC), VN: dia, PAGINA: String(v.pagina), PAGINA_FECHA: v.paginaFecha, APP_FECHA: fecha,
    }),
  });
  v.app = VC;
  v.appNombre = dia;
  v.appFecha = fecha;
  v.appSha = sha(fs.readFileSync(apk));
  v.fuenteSha = huella;
  nuevo.push('app');
}

if (!nuevo.length) {
  console.log('Nada nuevo: GitHub ya tiene esto.');
  process.exit(0);
}
fs.writeFileSync(vRuta, JSON.stringify(v, null, 2) + '\n');
console.log('Nuevo: ' + nuevo.join(' y ') + ` (mapa ${v.pagina}, app ${v.appNombre} · ${v.app})`);
if (!subir) process.exit(0);

corre('git', ['add', '-A']);
corre('git', ['commit', '-q', '-m', `Órbita: ${nuevo.join(' y ')} nuevos (${fecha.replace('T', ' ')})\n\n` +
  'Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>']);
corre('git', ['push', '-u', 'origin', 'HEAD']);
console.log('Subido. Las apps lo verán al tocar Actualizar (GitHub puede tardar unos minutos en servirlo).');
