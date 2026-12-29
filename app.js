'use strict';
const $ = s => document.querySelector(s), LI = $('#lista'), ED = $('#editor'), OT = $('#otra'), dlg = $('#dlg'), PANEL = Puente.panel;
const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => '&#' + c.charCodeAt(0) + ';');
const svg = p => '<svg viewBox="0 0 24 24" aria-hidden="true">' + p + '</svg>';
const I = {
  nota: svg('<path d="M6 3.5h12v17H6ZM9.5 8.500h5M9.5 12h5M9.5 15.500h3"/>'), globo: svg('<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="3"/>'), caja: svg('<path d="M4 8h16v12H4ZM3 4h18v4H3ZM10 12h4"/>'),
  copiar: svg('<rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V5a1 1 0 0 0-1-1H5a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h3"/>'), pegar: svg('<path d="M9 5H6v15h12V5h-3"/><rect x="9" y="3" width="6" height="4" rx="1"/>'), suma: svg('<path d="M12 5v14M5 12h14"/>'), bajar: svg('<path d="M12 3.500v11M7.5 10l4.5 4.5 4.5-4.500M4.5 15v5h15v-5"/>'),
  fijar: svg('<path d="M9 4h6l-1 6 4 4H6l4-4ZM12 14v6"/>'), borrar: svg('<path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"/>'), atras: svg('<path d="m15 5-7 7 7 7"/>'), compartir: svg('<circle cx="6" cy="12" r="2.5"/><circle cx="17" cy="6" r="2.5"/><circle cx="17" cy="18" r="2.5"/><path d="m8.2 10.800 6.600-3.600M8.2 13.200l6.600 3.600"/>'), foto: svg('<rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="9" cy="10" r="1.5"/><path d="m4 18 6-5 4 3 3-2 4 4"/>'), ok: svg('<path d="m5 12 5 5 9-10"/>')
};
for (const k in I) I[k] = I[k].replace(/\.([2568])00/g, '.$1');
let notas = [], act = null, q = '', sec = 'notas', minis = {};
document.body.classList.toggle('panel', PANEL);

let tT; function avisar(m) { const t = $('#toast'); t.textContent = m; t.classList.add('on'); clearTimeout(tT); tT = setTimeout(() => t.classList.remove('on'), 3200); }
const falla = e => avisar((e && e.message) || 'Algo no funcionó');
function preguntar(t, x, si, malo) {
  dlg.innerHTML = `<h2>${esc(t)}</h2><p>${esc(x)}</p><div class="fila"><button class="btn" data-n>Cancelar</button><button class="btn ${malo ? 'malo' : 'fuerte'}" data-y>${esc(si)}</button></div>`; dlg.showModal();
  return new Promise(ok => { let r = false; dlg.onclick = e => { if (e.target.closest('[data-y]')) { r = true; dlg.close(); } else if (e.target.closest('[data-n]') || e.target === dlg) dlg.close(); }; dlg.onclose = () => ok(r); });
}

/* ---- Lista ---- */
const nombre = n => n.titulo || (n.inicio || '').split('\n')[0].slice(0, 60) || (n.tipo === 'imagen' ? 'Imagen' : 'Sin título');
async function recargar() { notas = (await Puente.llamar('lista')).notas.sort((a, b) => (b.fijada - a.fijada) || (b.cambiada - a.cambiada)); if (act && act.id && !notas.some(n => n.id === act.id)) cerrarEditor(true); await pintar(); }
let vez = 0;
async function pintar() {
  if (!$('#q')) {
    LI.innerHTML = `${PANEL ? '' : '<h1>Mis notas</h1>'}<div class="busca"><input id="q" type="search" placeholder="Buscar en las notas" aria-label="Buscar en las notas" autocomplete="off" spellcheck="false"><button class="ic" id="bGuardar" aria-label="Guardar lo copiado">${I.bajar}</button><button class="btn fuerte" id="bNueva" aria-label="Nueva nota">${I.suma}</button></div><div id="cuerpo"></div>`;
    let t; $('#q').oninput = e => { q = e.target.value; clearTimeout(t); t = setTimeout(pintar, 160); }; $('#bNueva').onclick = nueva; $('#bGuardar').onclick = guardarCopiado;
  }
  const yo = ++vez, c = $('#cuerpo'); let l = notas;
  if (q.trim()) { const ids = new Set((await Puente.llamar('buscar', { q })).ids); if (yo !== vez) return; l = notas.filter(n => ids.has(n.id)); }
  if (!notas.length) c.innerHTML = `<div class="vacio"><h2>Todavía no hay notas</h2><p class="nota-chica">Copiá algo en cualquier app y guardalo acá. Queda en la libreta aunque el portapapeles lo pierda.</p><div class="fila"><button class="btn fuerte" data-g>${I.bajar} Guardar lo copiado</button></div></div>`;
  else if (!l.length) c.innerHTML = '<p class="nota-chica" style="margin-top:18px">Ninguna nota tiene esas palabras.</p>';
  else c.innerHTML = '<div class="notas">' + l.map(n => `<div class="nota${act && act.id === n.id ? ' act' : ''}" data-id="${esc(n.id)}"><button class="ver">${n.tipo === 'imagen' ? `<img alt="" data-mini="${esc(n.id)}" ${minis[n.id] ? `src="${minis[n.id]}"` : ''}>` : ''}<span><b>${n.fijada ? I.fijar : ''}<i>${esc(nombre(n))}</i></b>${n.descripcion ? `<small class="des">${esc(n.descripcion)}</small>` : ''}${n.tipo === 'imagen' ? (n.descripcion ? '' : '<small>Imagen</small>') : `<small${n.descripcion ? ' class="cod"' : ''}>${esc(n.inicio)}</small>`}</span></button><button class="copiar" aria-label="Copiar ${esc(nombre(n))}">${I.copiar}Copiar</button></div>`).join('') + '</div>';
  c.onclick = e => { if (e.target.closest('[data-g]')) return void guardarCopiado(); const d = e.target.closest('.nota'); if (!d) return; if (e.target.closest('.copiar')) copiar(d.dataset.id); else abrir(d.dataset.id); };
  for (const m of c.querySelectorAll('[data-mini]:not([src])')) { try { m.src = minis[m.dataset.mini] = (await Puente.llamar('imagen', { id: m.dataset.mini, max: 160 })).datos; } catch (e) { /* queda el recuadro */ } }
}
function copiado(que) { if (PANEL) { Puente.ventana('avisar', que); Puente.ventana('cerrar'); } else avisar(que); }
async function copiar(id) { try { await volcar(); const n = notas.find(x => x.id === id); await Puente.llamar('copiar', { id }); copiado('Copiado: ' + nombre(n || {})); } catch (e) { falla(e); } }

/* ---- Editor ---- */
let espera = null, sucio = false, cola = Promise.resolve();
async function abrir(id, foco) {
  await volcar(); const n = notas.find(x => x.id === id); if (!n) return;
  try {
    if (n.tipo === 'imagen') { const v = await Puente.llamar('imagen', { id, max: 1400 }); act = { id, tipo: 'imagen', titulo: n.titulo, descripcion: n.descripcion || '', fijada: n.fijada, v }; }
    else act = { id, tipo: 'texto', titulo: n.titulo, descripcion: n.descripcion || '', fijada: n.fijada, texto: (await Puente.llamar('leer', { id })).texto };
    mostrarEditor(foco); pintar();
  } catch (e) { falla(e); }
}
async function nueva() { await volcar(); act = { id: '', tipo: 'texto', titulo: '', descripcion: '', fijada: false, texto: '' }; mostrarEditor('txt'); pintar(); }
function mostrarEditor(foco) {
  const im = act.tipo === 'imagen'; sucio = false; document.body.classList.add('editando'); ED.hidden = false;
  ED.innerHTML = `<div class="ecab"><button class="ic volver" id="eVolver" aria-label="Volver a las notas">${I.atras}</button><input id="tit" maxlength="120" placeholder="Título" aria-label="Título" autocomplete="off" enterkeyhint="${im ? 'done' : 'next'}"><button class="ic" id="eBorrar" aria-label="Borrar la nota">${I.borrar}</button></div><textarea id="desc" rows="1" maxlength="300" placeholder="Descripción: para qué sirve" aria-label="Descripción" autocomplete="off" enterkeyhint="${im ? 'done' : 'next'}"></textarea>
    ${im ? `<div class="lamina"><img alt="${esc(act.titulo || 'Imagen guardada')}" src="${act.v.datos}"></div>` : '<textarea id="txt" aria-label="Texto de la nota" placeholder="Escribí o pegá el texto" spellcheck="false" autocapitalize="off" autocomplete="off" autocorrect="off"></textarea>'}
    <div class="cuenta" id="cta"></div><div class="herr"><button class="btn fuerte" id="eCopiar">${I.copiar}<span>Copiar</span></button>${im ? '' : `<button class="btn" id="ePegar">${I.pegar} Pegar</button>`}${PANEL ? '' : `<button class="ic" id="eComp" aria-label="Compartir">${I.compartir}</button>`}<button class="ic" id="eFijar" aria-label="Fijar arriba">${I.fijar}</button></div>`;
  const tit = $('#tit'), des = $('#desc'), x = $('#txt'); tit.value = act.titulo; des.value = act.descripcion; if (x) { x.value = act.texto; x.scrollTop = 0; }
  const cambia = () => { sucio = true; act.titulo = tit.value; act.descripcion = des.value; if (x) act.texto = x.value; clearTimeout(espera); espera = setTimeout(volcar, 500); cuenta(); };
  tit.oninput = cambia; des.oninput = () => { if (/\n/.test(des.value)) des.value = des.value.replace(/\s*\n\s*/g, ' '); crecer(); cambia(); }; crecer(); if (x) { x.oninput = cambia; x.onselect = x.onkeyup = x.onclick = cuenta; }
  tit.onkeydown = e => { if (e.key === 'Enter') { e.preventDefault(); des.focus(); } };
  des.onkeydown = e => { if (e.key === 'Enter') { e.preventDefault(); if (x) x.focus(); else des.blur(); } };
  $('#eVolver').onclick = () => cerrarEditor(); $('#eFijar').setAttribute('aria-pressed', !!act.fijada);
  $('#eCopiar').onclick = async () => { try { const s = marcado(); if (s) await Puente.llamar('copiar', { texto: s }); else { await volcar(); if (!im && !act.texto) { avisar('La nota está vacía'); return; } await Puente.llamar('copiar', im ? { id: act.id } : { texto: act.texto }); } copiado(s ? 'Selección copiada' : 'Copiado'); } catch (e) { falla(e); } };
  if (x) $('#ePegar').onclick = async () => { try { await Puente.esperarFoco(); const r = await Puente.llamar('portapapeles'); if (r.tipo === 'texto') { x.setRangeText(r.texto, x.selectionStart, x.selectionEnd, 'end'); cambia(); } else if (r.tipo === 'imagen') { avisar('Lo copiado es una imagen: quedó en una nota aparte'); recargar(); } else avisar('No hay nada copiado'); } catch (e) { falla(e); } };
  if (!PANEL) $('#eComp').onclick = async () => { try { await volcar(); await Puente.pedir('compartir', im ? { imagen: act.id } : { texto: marcado() || act.texto }); } catch (e) { falla(e); } };
  $('#eFijar').onclick = async () => { act.fijada = !act.fijada; $('#eFijar').setAttribute('aria-pressed', act.fijada); try { await volcar(true); if (act.id) await Puente.llamar('fijar', { id: act.id, si: act.fijada }); recargar(); avisar(act.fijada ? 'Fijada arriba' : 'Ya no está fijada'); } catch (e) { falla(e); } };
  $('#eBorrar').onclick = async () => { if (act.id || act.texto) { if (!await preguntar('¿Borrar esta nota?', `“${nombre({ ...act, inicio: act.texto })}” se borra de la libreta. No se puede deshacer.`, 'Borrar', true)) return; } clearTimeout(espera); sucio = false; try { await cola; if (act.id) await Puente.llamar('borrar', { id: act.id }); } catch (e) { falla(e); } cerrarEditor(true); recargar(); };
  cuenta(); if (foco) { const f = $('#' + foco); if (f) f.focus(); }
}
/* La descripción se ve entera: el campo toma el alto que necesita */
function crecer() { const d = $('#desc'); if (!d) return; d.style.height = 'auto'; d.style.height = d.scrollHeight + 1 + 'px'; }
const marcado = () => { const x = $('#txt'); return x && x.selectionEnd > x.selectionStart ? x.value.slice(x.selectionStart, x.selectionEnd) : ''; };
function cuenta() {
  const c = $('#cta'); if (!c || !act) return; if (act.tipo === 'imagen') { c.textContent = act.v.ancho + ' × ' + act.v.alto + ' píxeles'; return; }
  const x = $('#txt'), v = x.value, l = v.split('\n').length, en = v.slice(0, x.selectionStart).split('\n').length, s = marcado();
  c.textContent = `Línea ${en} de ${l} · ${v.length.toLocaleString('es')} caracteres`; $('#eCopiar span').textContent = s ? 'Copiar selección' : 'Copiar';
}
/* Guarda lo pendiente. Va en fila para que dos guardados seguidos no creen dos notas. */
function volcar(forzar) {
  clearTimeout(espera); const a = act; if (!a || (!sucio && forzar !== true)) return cola; sucio = false;
  if (!a.id && !(a.texto || '').trim() && !(a.titulo || '').trim() && !(a.descripcion || '').trim()) return cola;
  const d = { titulo: a.titulo || '', descripcion: a.descripcion || '', texto: a.texto || '' };
  cola = cola.then(async () => {
    try { if (a.tipo === 'imagen') await Puente.llamar('titular', { id: a.id, titulo: d.titulo, descripcion: d.descripcion }); else { const n = await Puente.llamar('guardar', { id: a.id, ...d }); if (!a.id && a.fijada) await Puente.llamar('fijar', { id: n.id, si: true }); a.id = n.id; } const y = await Puente.llamar('lista'); notas = y.notas.sort((p, r) => (r.fijada - p.fijada) || (r.cambiada - p.cambiada)); if (!PANEL || !act) pintar(); }
    catch (e) { if (act === a) sucio = true; falla(e); }
  });
  return cola;
}
function cerrarEditor(ya) { if (!ya) volcar(); act = null; ED.hidden = true; ED.innerHTML = ''; document.body.classList.remove('editando'); Puente.ventana('escribiendo', false); if (!ya) cola.then(recargar); }

/* ---- Guardar lo copiado ---- */
async function guardarCopiado() {
  try {
    await volcar(); await Puente.esperarFoco(); const r = await Puente.llamar('portapapeles');
    if (r.tipo === 'nada') { avisar('No hay nada copiado. Copiá algo y volvé a tocar.'); return; }
    if (r.tipo === 'imagen') { await recargar(); await abrir(r.nota.id); avisar('Imagen guardada. Ponele un título.'); return; }
    const ini = r.texto.trim().slice(0, 160);
    for (const n of notas) if (n.tipo === 'texto' && n.inicio === ini && (await Puente.llamar('leer', { id: n.id })).texto === r.texto) { await abrir(n.id); avisar('Ya la tenías guardada'); return; }
    if (r.delicado && !await preguntar('Parece una contraseña', 'La app donde lo copiaste lo marcó como privado. En la libreta queda a la vista de quien use tu teléfono.', 'Guardar igual')) return;
    const n = await Puente.llamar('guardar', { id: '', titulo: '', texto: r.texto }); await recargar(); await abrir(n.id); avisar('Guardado. Ponele un título para encontrarlo.');
  } catch (e) { falla(e); }
}

/* ---- Secciones de la app ---- */
const SEC = [['notas', I.nota, 'Notas'], ['globo', I.globo, 'Globo'], ['respaldo', I.caja, 'Respaldo']];
if (!PANEL) { $('#nav').innerHTML = SEC.map(([k, i, n]) => `<button data-s="${k}">${i}${n}</button>`).join(''); $('#nav').onclick = e => { const b = e.target.closest('[data-s]'); if (b) ir(b.dataset.s); }; }
async function ir(s) {
  $('#toast').classList.remove('on');
  if (act && s !== 'notas') cerrarEditor(); sec = s; document.querySelectorAll('#nav button').forEach(b => { if (b.dataset.s === s) b.setAttribute('aria-current', 'page'); else b.removeAttribute('aria-current'); });
  OT.hidden = s === 'notas'; LI.hidden = s !== 'notas' && innerWidth < 900; if (s === 'notas') recargar(); if (s === 'globo') pGlobo(); if (s === 'respaldo') pRespaldo(); OT.scrollTop = 0;
}
async function pGlobo() {
  const e = await Puente.llamar('estado'); if (sec !== 'globo') return;
  OT.innerHTML = `<h1>El globo</h1><p>Flota sobre las otras apps. Al tocarlo salen tres opciones: <b>Mis notas</b>, <b>Guardar lo copiado</b> y <b>Nueva nota</b>.</p>
    <div class="paso"><b>${e.permiso ? `<span class="hecho">${I.ok}</span>` : ''}1. Permiso para mostrarse sobre otras apps</b>${e.permiso ? '<p class="nota-chica">Listo.</p>' : `<p class="nota-chica">Se da una sola vez. Buscá “Libreta flotante” en la lista y activalo.</p><button class="btn fuerte" id="gPermiso">Dar el permiso</button><p class="nota-chica">Si Android dice que es un ajuste restringido: abrí la información de la app, tocá los tres puntos de arriba, elegí “Permitir ajustes restringidos” y volvé a intentarlo.</p><button class="btn" data-info>Abrir información de la app</button>`}</div>
    <div class="paso"><b>${e.globo ? `<span class="hecho">${I.ok}</span>` : ''}2. Mostrar el globo</b><button class="btn ${e.globo ? '' : 'fuerte'}" id="gVer" ${e.permiso ? '' : 'disabled style="opacity:.5"'}>${e.globo ? 'Ocultar el globo' : 'Mostrar el globo'}</button></div>
    <div class="paso"><b>3. Que el teléfono no lo cierre</b><p class="nota-chica">Xiaomi y otras marcas cierran apps para ahorrar batería. En la información de la app, activá “Inicio automático” y poné el ahorro de batería en “Sin restricciones”.</p><button class="btn" data-info>Abrir información de la app</button></div>
    <h2>Cómo se usa</h2><p class="nota-chica">Arrastralo para cambiarlo de lugar. Para ocultarlo, llevalo hasta la cruz que aparece abajo.</p><p class="nota-chica">También podés guardar sin el globo: en muchas apps, al seleccionar un texto o tocar Compartir, aparece “Guardar en Libreta”.</p>`;
  const h = (m, o) => Puente.pedir(m, o).catch(falla); if ($('#gPermiso')) $('#gPermiso').onclick = () => h('permiso'); OT.querySelectorAll('[data-info]').forEach(b => { b.onclick = () => h('ajustesApp'); });
  $('#gVer').onclick = async () => { await h('globo', { si: !e.globo }); setTimeout(pGlobo, 350); };
}
async function pRespaldo(m = '') {
  const e = await Puente.llamar('estado'); await recargar(); if (sec !== 'respaldo') return;
  OT.innerHTML = `<h1>Respaldo</h1><p>Las notas están solo dentro de la app. <b>Si la desinstalás, se borran.</b> El respaldo es un archivo con todas tus notas e imágenes.</p>${m ? `<div class="paso" role="status"><b><span class="hecho">${I.ok}</span>${m}</b></div>` : ''}
    <div class="paso"><b>Exportar</b><p class="nota-chica">${notas.length === 1 ? '1 nota' : notas.length + ' notas'}. Último respaldo: ${e.respaldo ? new Date(e.respaldo).toLocaleDateString('es', { day: 'numeric', month: 'long', year: 'numeric' }) : 'ninguno todavía'}.</p><button class="btn fuerte" id="rExp" ${notas.length ? '' : 'disabled style="opacity:.5"'}>${I.bajar} Exportar respaldo</button></div>
    <div class="paso"><b>Cargar</b><p class="nota-chica">Elegí el archivo <b style="display:inline">respaldo-libreta-….zip</b> tal cual, sin descomprimir. Se suma a lo que ya tenés, no borra nada. Si una nota está en los dos lados, queda la más nueva.</p><button class="btn" id="rImp">${I.caja} Cargar un respaldo</button></div>
    <p class="nota-chica">El archivo no lleva contraseña: quien lo abra puede leer las notas.</p>`;
  $('#rExp').onclick = async () => { const d = new Date(), f = [d.getFullYear(), d.getMonth() + 1, d.getDate()].map(x => String(x).padStart(2, '0')).join('-'); try { $('#rExp').disabled = true; const r = await Puente.pedir('exportar', { nombre: `respaldo-libreta-${f}.zip` }); await pRespaldo(r.descargas ? `Guardado en Descargas: ${esc(r.nombre)}` : 'Respaldo listo. Tocá abajo para guardarlo.'); const b = document.createElement('button'); b.className = 'btn'; b.innerHTML = I.compartir + ' Enviarlo a Drive u otra app'; b.onclick = () => Puente.pedir('compartirRespaldo').catch(falla); OT.querySelector('[role=status]').append(b); } catch (x) { falla(x); pRespaldo(); } };
  $('#rImp').onclick = async () => { try { const r = await Puente.pedir('importar'); if (r.cancelado) return; minis = {}; await pRespaldo(r.nuevas || r.actualizadas ? `Listo: ${r.nuevas} ${r.nuevas === 1 ? 'nota nueva' : 'notas nuevas'}${r.actualizadas ? ` y ${r.actualizadas} ${r.actualizadas === 1 ? 'actualizada' : 'actualizadas'}` : ''}` : 'Ya tenías todas esas notas'); } catch (x) { falla(x); } };
}

/* ---- Ventana flotante, botón Atrás y arranque ---- */
if (PANEL) {
  const campo = e => e && e.matches && e.matches('input,textarea');
  document.addEventListener('focusin', e => { if (campo(e.target)) Puente.ventana('escribiendo', true); });
  document.addEventListener('focusout', () => setTimeout(() => { if (!campo(document.activeElement)) Puente.ventana('escribiendo', false); }, 200));
}
async function entrar(ruta) {
  await tema(); if (dlg.open) dlg.close(); if (act) cerrarEditor(); await cola; q = ''; if ($('#q')) $('#q').value = ''; LI.scrollTop = 0; await recargar();
  if (ruta === 'nueva') nueva(); if (ruta === 'copiado') guardarCopiado();
}
function atras() { if (dlg.open) dlg.close(); else if (act) cerrarEditor(); else if (PANEL) Puente.ventana('cerrar'); else if (sec !== 'notas') ir('notas'); else if (Puente.App) Puente.App.minimizeApp(); }
if (Puente.App) Puente.App.addListener('backButton', atras);
async function tema() { try { const e = await Puente.llamar('estado'); document.documentElement.dataset.tema = e.oscuro ? 'oscuro' : 'claro'; $('meta[name=theme-color]').content = e.oscuro ? '#16151a' : '#f3f3f5'; if (Puente.Barras) Puente.Barras.setStyle({ style: e.oscuro ? 'DARK' : 'LIGHT' }).catch(() => {}); } catch (e) { /* colores claros */ } }
matchMedia('(prefers-color-scheme:dark)').addEventListener('change', tema);
document.addEventListener('visibilitychange', () => { if (document.hidden) volcar(); else if (!PANEL) { if (sec === 'globo') pGlobo(); else if (!act) recargar(); } });
addEventListener('resize', () => { crecer(); LI.hidden = sec !== 'notas' && innerWidth < 900; });
tema().then(() => PANEL ? recargar() : ir('notas')).catch(falla).then(() => Puente.ventana('lista-ya'));
