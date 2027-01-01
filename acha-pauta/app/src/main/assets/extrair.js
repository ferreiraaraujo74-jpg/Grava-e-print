(function () {
  // texto que a pessoa selecionou com o dedo vale mais que a escolha automática
  var s = String(getSelection()).trim();
  if (s.split(/\s+/).length >= 30) return s.slice(0, 8000);
  var fora = 'nav,footer,aside,header,form,figure,button,[role=dialog],[aria-modal=true]', notas = new Map(), ps = [];
  document.querySelectorAll('p,h2,h3,li,blockquote').forEach(function (p) {
    if (p.closest(fora) || (p.tagName !== 'P' && p.querySelector('p'))) return;
    var t = (p.innerText || '').replace(/\s+/g, ' ').trim(), links = 0;
    if (!t || !p.getClientRects().length) return;
    p.querySelectorAll('a').forEach(function (a) { links += (a.innerText || '').length; });
    if (links > t.length * 0.6) return;
    ps.push([p, t]);
    if (p.tagName !== 'P' || t.length < 40) return;
    for (var e = p.parentElement, k = 1; e && k <= 3; e = e.parentElement, k++) notas.set(e, (notas.get(e) || 0) + t.length / k);
  });
  var melhor = null, n = 0;
  notas.forEach(function (v, e) { if (v > n) { n = v; melhor = e; } });
  if (melhor && melhor.closest('article')) melhor = melhor.closest('article');
  if (!melhor) return '';
  return ps.filter(function (x) { return melhor.contains(x[0]); }).map(function (x) { return x[1]; })
    .filter(function (t, i, a) { return a.indexOf(t) === i; }).join('\n').slice(0, 8000);
})()
