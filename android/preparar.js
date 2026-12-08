// Prepara la página de la app igual que Orbita.exe (Preparar en Orbita.cs): título «Órbita» y modo «solo el mapa», que
// esconde la cabecera y el panel de ajustes del laboratorio. Con un teclado conectado, F2 los muestra u oculta, como en el
// .exe. No lleva el aviso «F2 · F11» del .exe: en el teléfono y la tableta no hay teclas.
// Dentro de la app (si existe window.OrbitaApp) añade «Acerca de», encima de los botones del zoom, con «Actualizar».
// Uso: node preparar.js <laboratorio.html> <salida.html>
const fs = require('fs');
const [entrada, salida] = process.argv.slice(2);
let html = fs.readFileSync(entrada, 'utf8');

const CABEZA = `<style id="app-orbita">
html.solo-mapa .cab,html.solo-mapa .panel{display:none!important}
html.solo-mapa .app{display:block;height:100vh;height:100dvh}
html.solo-mapa .cuerpo{display:block;height:100%}
html.solo-mapa .mapa{height:100%!important;min-height:0!important}
/* Acerca de: un botón más encima de los del zoom, con un hilo entre medias; el punto avisa de una versión nueva */
.app-acerca-btn{position:relative}
.app-acerca-btn.app-suelto{position:fixed;right:16px;bottom:16px;z-index:4}
.app-sep{display:block;height:1px;margin:0 4px;background:var(--hilo)}
.app-punto{position:absolute;top:1px;right:1px;width:8px;height:8px;border-radius:50%;background:var(--ui-acento);box-shadow:0 0 0 2px var(--papel-alto)}
.app-punto[hidden]{display:none}
.app-acerca{position:fixed;inset:0;z-index:60;display:grid;place-items:center;padding:16px}
.app-acerca[hidden]{display:none}
.app-velo{position:absolute;inset:0;background:rgba(8,10,12,.42)}
.app-caja{position:relative;box-sizing:border-box;width:min(380px,100%);max-height:100%;overflow:auto;padding:20px 22px 18px;
  background:var(--papel-alto);border:1px solid var(--hilo);border-radius:var(--radio-ficha);color:var(--tinta);
  font-family:var(--font-mapa),Nunito,"Segoe UI",sans-serif;box-shadow:0 18px 48px rgba(0,0,0,.28);animation:app-entra .18s cubic-bezier(.2,0,.2,1)}
@keyframes app-entra{from{opacity:0;transform:translateY(6px)}}
.app-caja h2{margin:0 0 4px}
.app-sub{margin:0 0 16px;color:var(--tinta-suave);font-size:14px;line-height:20px}
.app-ver{display:grid;grid-template-columns:auto 1fr;gap:6px 16px;margin:0 0 12px;font-size:14px;line-height:20px}
.app-ver dt{color:var(--tinta-suave)}
.app-ver dd{margin:0}
.app-estado{min-height:20px;margin:0 0 16px;font-size:14px;line-height:20px}
.app-estado.es-error{color:var(--ui-aviso)}
.app-acc{display:flex;justify-content:flex-end;gap:8px;flex-wrap:wrap}
.app-acc .btn{font:inherit;font-size:14px}
.app-acc .btn:not(.primario){color:var(--ui-texto)}
.app-gh{display:inline-block;margin-top:14px;font-size:13px;color:var(--tinta-suave)}
.app-caja :focus-visible{outline:2px solid var(--foco,var(--ui-acento));outline-offset:2px}
.app-aviso{position:fixed;left:50%;bottom:20px;transform:translateX(-50%);z-index:55;box-sizing:border-box;max-width:calc(100% - 32px);
  padding:8px 14px;border-radius:999px;background:var(--ui-panel);color:var(--ui-texto);border:1px solid var(--ui-linea);
  box-shadow:0 6px 20px var(--ui-sombra);font:13px/18px Nunito,"Segoe UI",sans-serif;pointer-events:none;transition:opacity .4s}
@media (prefers-reduced-motion:reduce){.app-caja{animation:none}.app-aviso{transition:none}}
</style>
<script>(function(){var h=document.documentElement,lab=false;try{lab=localStorage.getItem('orbita-app-lab')==='1';}catch(e){}if(!lab)h.classList.add('solo-mapa');})();</script>
`;

const PIE = `<script>(function(){
  var h=document.documentElement;document.title='Órbita';
  function poner(lab){h.classList.toggle('solo-mapa',!lab);try{localStorage.setItem('orbita-app-lab',lab?'1':'0');}catch(e){}}
  window.addEventListener('keydown',function(e){if(e.key==='F2'){e.preventDefault();poner(h.classList.contains('solo-mapa'));}});
})();</script>
<script>(function(){
  /* Acerca de, solo dentro de la app de Android (la app pone OrbitaApp) */
  var A=window.OrbitaApp;if(!A||!A.version)return;
  function $(i){return document.getElementById(i);}
  function datos(){try{return JSON.parse(A.version());}catch(e){return {};}}
  function fecha(iso,hora){if(!iso)return '';var d=new Date(iso);if(isNaN(d))return String(iso);
    var o={day:'numeric',month:'long',year:'numeric'};if(hora){o.hour='numeric';o.minute='2-digit';}
    try{return new Intl.DateTimeFormat('es',o).format(d);}catch(e){return String(iso);}}
  var b=document.createElement('button');b.type='button';b.className='atras app-acerca-btn';b.id='app-acerca-btn';
  b.title='Acerca de Órbita';b.setAttribute('aria-haspopup','dialog');b.setAttribute('aria-expanded','false');
  b.innerHTML='<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/></svg><span class="app-punto" hidden></span>';
  var punto=b.lastChild;
  function etiqueta(){b.setAttribute('aria-label',punto.hidden?'Acerca de Órbita':'Acerca de Órbita: hay una versión nueva');}
  etiqueta();
  var z=$('zoom');
  if(z){var sep=document.createElement('span');sep.className='app-sep';sep.setAttribute('aria-hidden','true');
    z.insertBefore(sep,z.firstChild);z.insertBefore(b,z.firstChild);z.setAttribute('aria-label','Controles del mapa');}
  else{b.classList.add('app-suelto');document.body.appendChild(b);}

  var v=document.createElement('div');v.className='app-acerca';v.hidden=true;
  v.innerHTML='<div class="app-velo" data-cerrar></div>'+
    '<section class="app-caja" role="dialog" aria-modal="true" aria-labelledby="app-t" aria-describedby="app-d">'+
    '<h2 class="titulo-ficha" id="app-t">Órbita</h2>'+
    '<p class="app-sub" id="app-d">El mapa, en tu teléfono y tu tableta. Con internet, Actualizar baja lo último que haya en GitHub.</p>'+
    '<dl class="app-ver"><dt>Mapa</dt><dd id="app-v-mapa"></dd><dt>App</dt><dd id="app-v-app"></dd></dl>'+
    '<p class="app-estado" id="app-estado" role="status" aria-live="polite"></p>'+
    '<div class="app-acc"><button type="button" class="btn" data-cerrar>Cerrar</button>'+
    '<button type="button" class="btn primario" id="app-act">Actualizar</button></div>'+
    '<a class="app-gh" id="app-gh" href="https://github.com/garabatoscuba/orbita">Ver en GitHub</a></section>';
  document.body.appendChild(v);
  var est=$('app-estado'),act=$('app-act'),caja=v.querySelector('.app-caja'),app=document.querySelector('.app');
  var abierta=false,ocupado=false;
  function decir(t,error){est.textContent=t||'';est.classList.toggle('es-error',!!error);}
  function ocupar(si){ocupado=si;act.disabled=si;act.textContent=si?'Actualizando…':'Actualizar';}
  function rellenar(){var d=datos();
    $('app-v-mapa').textContent=fecha(d.paginaFecha,true)||'—';
    $('app-v-app').textContent=fecha(d.appFecha,false)||d.app||'—';
    if(typeof d.repositorio==='string'&&d.repositorio.indexOf('https://')===0)$('app-gh').href=d.repositorio;
    if(d.nueva!==undefined)window.orbitaNueva(!!d.nueva);
    ocupar(!!d.trabajando);
    if(!ocupado)decir(d.nueva?'Hay una versión nueva. Toca Actualizar.':'');}
  function abrir(){if(abierta)return;abierta=true;rellenar();v.hidden=false;if(app)app.inert=true;
    b.setAttribute('aria-expanded','true');(ocupado?caja.querySelector('.btn[data-cerrar]'):act).focus();}
  function cerrar(){if(!abierta)return;abierta=false;v.hidden=true;if(app)app.inert=false;
    b.setAttribute('aria-expanded','false');b.focus();}
  b.addEventListener('click',abrir);
  v.addEventListener('click',function(e){if(e.target.closest('[data-cerrar]'))cerrar();});
  act.addEventListener('click',function(){if(ocupado)return;ocupar(true);decir('Buscando novedades…');A.actualizar();});
  /* Con la ventana abierta, las teclas no llegan al mapa: Esc la cierra y Tab no sale de ella */
  window.addEventListener('keydown',function(e){if(!abierta)return;
    if(e.key==='Escape'){e.preventDefault();cerrar();}
    else if(e.key==='Tab'){var f=[].slice.call(caja.querySelectorAll('button:not(:disabled),a[href]')),i=f.indexOf(document.activeElement);
      if(e.shiftKey&&i<=0){e.preventDefault();f[f.length-1].focus();}
      else if(!e.shiftKey&&i===f.length-1){e.preventDefault();f[0].focus();}}
    e.stopImmediatePropagation();},true);

  var aviso=null,tAviso=0;
  function tostada(t){if(!aviso){aviso=document.createElement('div');aviso.className='app-aviso';aviso.setAttribute('role','status');document.body.appendChild(aviso);}
    aviso.textContent=t;aviso.style.opacity='1';clearTimeout(tAviso);tAviso=setTimeout(function(){aviso.style.opacity='0';},4000);}
  var FIN={'al-dia':1,'hecho':1,'error':1,'permiso':1};
  /* Lo que va contando la app mientras actualiza */
  window.orbitaAviso=function(o){if(!o)return;
    if(o.nueva===false)window.orbitaNueva(false);
    ocupar(!FIN[o.estado]);decir(o.texto,o.estado==='error');
    if(!abierta&&FIN[o.estado])tostada(o.texto);};
  window.orbitaNueva=function(si){punto.hidden=!si;etiqueta();};
  /* Atrás de Android: cierra lo abierto o sube un nivel; en Lo social, 'salir' */
  window.orbitaAtras=function(){
    if(abierta){cerrar();return 'ok';}
    var hj=$('hoja'),a=$('atras'),i=$('insp');
    var ab=(hj&&hj.classList.contains('ver'))||(i&&i.classList.contains('ver'));
    if(!ab&&(!a||a.disabled))return 'salir';
    document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}));return 'ok';};
})();</script>
`;

const antes = html.length;
html = html.replace(/<title>[^<]*<\/title>/i, '<title>Órbita</title>');
const c = html.search(/<\/head>/i);
if (c < 0) throw new Error('Falta </head>');
html = html.slice(0, c) + CABEZA + html.slice(c);
const p = html.toLowerCase().lastIndexOf('</body>');
html = p >= 0 ? html.slice(0, p) + PIE + html.slice(p) : html + PIE;
fs.writeFileSync(salida, html);
console.log('preparada: ' + antes + ' → ' + html.length + ' caracteres');
