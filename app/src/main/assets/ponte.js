/* Ponte RotaLucro <-> Semáforo nativo (injetada pelo app Android). */
(function () {
  var N = window.RotaLucroNativo;
  if (!N || window.__rotaPonte) return;
  window.__rotaPonte = true;
  window.RotaLucroApp = { nativo: true };

  function norm(s) {
    return String(s || '').toLowerCase().normalize('NFD')
      .replace(/[̀-ͯ]/g, '').replace(/\s+/g, ' ').trim();
  }

  /* Texto do rótulo de um campo (label, aria-label, placeholder ou texto ao redor). */
  function rotulo(el) {
    var t = '';
    if (el.id) {
      var l = document.querySelector('label[for="' + CSS.escape(el.id) + '"]');
      if (l) t = l.textContent;
    }
    if (!t && el.closest('label')) t = el.closest('label').textContent;
    if (!t) t = el.getAttribute('aria-label') || el.getAttribute('placeholder') || el.name || '';
    var p = el.parentElement;
    for (var i = 0; i < 3 && p && norm(t).length < 3; i++) {
      var c = p.cloneNode(true);
      c.querySelectorAll('input,select,textarea,button').forEach(function (x) { x.remove(); });
      var tt = norm(c.textContent);
      if (tt && tt.length < 90) t = tt;
      p = p.parentElement;
    }
    return norm(t);
  }

  function campos(chave) {
    var k = norm(chave), out = [];
    document.querySelectorAll('input,select,textarea').forEach(function (el) {
      if (rotulo(el).indexOf(k) !== -1) out.push(el);
    });
    return out;
  }

  function num(v) {
    if (v == null) return NaN;
    v = String(v).replace(/[^\d,.\-]/g, '');
    if (v.indexOf(',') !== -1) v = v.replace(/\./g, '').replace(',', '.');
    return parseFloat(v);
  }

  function ler(chave) {
    var l = campos(chave);
    for (var i = 0; i < l.length; i++) {
      if (l[i].type === 'checkbox' || l[i].type === 'radio') continue;
      var n = num(l[i].value);
      if (!isNaN(n)) return n;
    }
    return NaN;
  }

  function lerChave(chave) {
    var l = campos(chave);
    for (var i = 0; i < l.length; i++) if (l[i].type === 'checkbox') return l[i].checked;
    return null;
  }

  /* Lê metas e custos da aba Cálculo / Semáforo e manda pro app. */
  function sync() {
    try {
      var c = {
        metaKm: ler('meta de ganho por km'),
        metaHora: ler('meta de ganho por hora'),
        minValor: ler('valor minimo da corrida'),
        minNota: ler('nota minima do passageiro')
      };
      var comb = ler('preco do combustivel'), cons = ler('consumo do carro'),
          man = ler('manutencao (r$ por mes)'), seg = ler('seguro + ipva'),
          kmMes = ler('km rodados por mes');
      if (comb > 0 && cons > 0) {
        var fixo = kmMes > 0 ? ((man > 0 ? man : 0) + (seg > 0 ? seg : 0)) / kmMes : 0;
        c.custoKm = comb / cons + fixo;
      }
      var voz = lerChave('voz');
      if (voz !== null) c.falar = voz;

      var limpo = {};
      Object.keys(c).forEach(function (k) {
        var v = c[k];
        if (typeof v === 'boolean' || (typeof v === 'number' && isFinite(v) && v >= 0)) limpo[k] = v;
      });
      if (Object.keys(limpo).length) N.salvarConfig(JSON.stringify(limpo));
    } catch (e) { /* ignora */ }
  }
  window.__rotaPonteSync = sync;

  var t = null;
  function agendar() { clearTimeout(t); t = setTimeout(sync, 600); }
  document.addEventListener('input', agendar, true);
  document.addEventListener('change', agendar, true);
  document.addEventListener('click', agendar, true);
  setTimeout(sync, 800); setTimeout(sync, 3000);

  /* Preenche um campo do jeito que React/Vue/JS puro percebem. */
  function definir(chave, v) {
    var el = campos(chave).filter(function (e) { return e.type !== 'checkbox'; })[0];
    if (!el) return false;
    var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    var setter = Object.getOwnPropertyDescriptor(proto, 'value').set;
    setter.call(el, String(v));
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  }

  /* Recebe a corrida lida na Uber/99/inDrive. */
  window.__rotaCorrida = function (d) {
    window.RotaLucroApp.ultimaCorrida = d;
    try {
      definir('valor da corrida', d.valor.toFixed(2));
      definir('distancia da corrida', d.kmViagem.toFixed(1));
      definir('tempo estimado', Math.round(d.minutos));
      definir('deslocamento ate o passageiro', d.kmBusca.toFixed(1));
      if (d.nota != null) definir('nota do passageiro', d.nota.toFixed(2));
    } catch (e) { /* ignora */ }
    try { window.dispatchEvent(new CustomEvent('rotalucro:corrida', { detail: d })); } catch (e) {}
    if (typeof window.onRotaLucroCorrida === 'function') {
      try { window.onRotaLucroCorrida(d); } catch (e) {}
    }
  };
})();
