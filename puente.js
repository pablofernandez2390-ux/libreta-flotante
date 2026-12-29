'use strict';
/* Une la interfaz con el teléfono. La misma página corre en la app, en el panel flotante y, solo con textos, en un navegador. */
const Puente = (() => {
  const C = window.Capacitor, P = C && C.isNativePlatform && C.isNativePlatform() ? C.Plugins : null, L = P && P.Libreta, F = window.LibretaNativa || null;
  let conFoco = false; const esperan = [];
  /* Navegador común: textos en localStorage */
  const web = (() => {
    const K = 'libreta', leer = () => { try { return JSON.parse(localStorage.getItem(K)) || []; } catch (e) { return []; } }, poner = a => localStorage.setItem(K, JSON.stringify(a));
    const una = (a, id) => { const n = a.find(x => x.id === id); if (!n) throw new Error('Esa nota ya no está'); return n; };
    const plano = s => s.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
    const sin = ({ texto, ...n }) => n;
    return {
      lista: () => ({ notas: leer().map(sin) }), leer: d => ({ texto: una(leer(), d.id).texto }),
      guardar: d => { const a = leer(); let n = d.id ? una(a, d.id) : null; if (!n) { n = { id: Date.now().toString(36) + a.length, tipo: 'texto', fijada: false, creada: Date.now() }; a.push(n); } Object.assign(n, { titulo: d.titulo.trim(), descripcion: (d.descripcion || '').trim(), texto: d.texto, inicio: d.texto.trim().slice(0, 160), cambiada: Date.now() }); poner(a); return sin(n); },
      titular: d => { const a = leer(); una(a, d.id).titulo = d.titulo; poner(a); return {}; }, fijar: d => { const a = leer(); una(a, d.id).fijada = d.si; poner(a); return {}; }, borrar: d => { poner(leer().filter(n => n.id !== d.id)); return {}; },
      buscar: d => { const p = plano(d.q).trim().split(/\s+/); return { ids: leer().filter(n => p.every(w => plano(n.titulo + '\n' + (n.descripcion || '') + '\n' + n.texto).includes(w))).map(n => n.id) }; },
      copiar: async d => { await navigator.clipboard.writeText('texto' in d ? d.texto : una(leer(), d.id).texto); return {}; },
      portapapeles: async () => { const t = await navigator.clipboard.readText(); return t ? { tipo: 'texto', texto: t } : { tipo: 'nada' }; },
      estado: () => ({ oscuro: matchMedia('(prefers-color-scheme:dark)').matches, permiso: false, globo: false, respaldo: 0 })
    };
  })();
  async function llamar(que, datos = {}) {
    let r;
    if (F) r = JSON.parse(F.llamar(que, JSON.stringify(datos)));
    else if (L) r = JSON.parse((await L.llamar({ que, datos: JSON.stringify(datos) })).json);
    else { if (!web[que]) throw new Error('Eso solo funciona en el teléfono'); r = await web[que](datos); }
    if (r.error) throw new Error(r.error); return r;
  }
  return {
    panel: !!F, tel: !!L, App: P && P.App, Barras: P && P.SystemBars, llamar,
    /* Cosas de la ventana flotante; en la app no hacen nada */
    ventana: (que, dato = '') => { if (F) F.llamar(que, String(dato)); },
    /* Android solo deja leer el portapapeles a la ventana que tiene el foco */
    foco: si => { conFoco = si; if (si) esperan.splice(0).forEach(f => f()); },
    esperarFoco: () => !F || conFoco ? Promise.resolve() : new Promise(ok => { esperan.push(ok); setTimeout(ok, 1500); }),
    pedir: (m, o = {}) => L ? L[m](o) : Promise.reject(new Error('Eso solo funciona en la app del teléfono'))
  };
})();
