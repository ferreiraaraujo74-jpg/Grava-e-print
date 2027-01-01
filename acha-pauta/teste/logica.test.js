const L = require('../app/src/main/assets/logica.js'), A = require('assert');
// textos inventados, só para teste
const noticia = `0:00
A prefeitura de Campo Azul anunciou ontem o fechamento da ponte do Rio Claro.
0:07
7 segundos
Segundo o prefeito Marcos Tavares, a ponte do Rio Claro tem rachaduras graves.
0:15
[Música] A Defesa Civil vistoriou a ponte e pediu a interdição imediata.
1:02:10
Moradores protestaram contra a interdição. Tavares disse que a obra custa 12 milhões.
1:02:20
A Defesa Civil confirmou que a interdição vale por seis meses. Use o cupom ABC e ganhe desconto na loja parceira do canal agora.`;
const s = L.ler(noticia);
A.equal(s.length, 5); A.equal(s[1].t, 7); A(s[1].x.startsWith('Segundo o prefeito')); A.equal(s[3].t, 3730); A(!s[2].x.includes('Música'));
const r = L.assuntos(s.map(x => x.x).join(' ')); console.log(r);
A(r.length >= 3 && r.length <= 5); const j = JSON.stringify(r); A(/Marcos Tavares/.test(j) && /Defesa Civil/.test(j) && /ponte|Rio Claro/.test(j));
// legenda automática: sem ponto nem maiúscula
const auto = `gente hoje eu quero falar sobre ansiedade e controle emocional porque a ansiedade toma conta da mente quando a gente perde o controle emocional
e aí a respiração profunda ajuda muito a respiração profunda acalma a mente e a ansiedade diminui o controle emocional volta`;
const q = L.assuntos(auto); console.log(q); A(/controle emocional/.test(JSON.stringify(q)) && /ansiedade/.test(JSON.stringify(q)));
const srt = L.ler('1\n00:00:01,000 --> 00:00:03,000\nOlá pessoal\n\n2\n00:01:04,500 --> 00:01:06,000\n<i>Segunda fala</i>');
A.deepEqual(srt, [{ t: 1, x: 'Olá pessoal' }, { t: 64, x: 'Segunda fala' }]);
A.equal(L.ler('20 minutos depois ele saiu')[0].x, '20 minutos depois ele saiu');
A.equal(L.ler('0:05\n20 minutos depois ele saiu')[0].x, '20 minutos depois ele saiu');
A.equal(L.ler('1:05\n1 minuto e 5 segundosentão vamos')[0].x, 'então vamos');
A.equal(L.idVideo('veja https://www.youtube.com/watch?app=m&v=abcdefghijk&t=3'), 'abcdefghijk');
A.equal(L.idVideo('https://youtu.be/abcdefghijk?si=x'), 'abcdefghijk'); A.equal(L.idVideo('oi'), null);
A.equal(L.relogio(3730), '1:02:10');
const f = L.falas(s, 'Defesa Civil interdição'); A(f.length && !/cupom/.test(JSON.stringify(f))); A.deepEqual(L.assuntos(''), []); A.deepEqual(L.ler(''), []);
// o caso do retorno: a fala só comenta outros assuntos
let pr = L.principal({ titulo: 'VOLTEI!!! 🔥 #shorts', canal: 'Zé Exemplo', fala: noticia });
console.log(pr); A(/Zé Exemplo está de volta/.test(pr.principal)); A.equal(pr.qs[0].busca, 'Zé Exemplo volta YouTube'); A(pr.qs.length <= 5 && pr.qs.length > 3);
pr = L.principal({ titulo: 'As notícias da semana', canal: 'Zé Exemplo', fala: 'ok', dias: 1500 }); A(/depois de 4 anos/.test(pr.principal));
pr = L.principal({ titulo: 'O Brasil voltou a crescer no trimestre', canal: 'Jornal Tal', fala: noticia, dias: 1 }); A.equal(pr.principal, 'O Brasil voltou a crescer no trimestre'); A(!/volta YouTube/.test(JSON.stringify(pr)));
pr = L.principal({ titulo: 'X', canal: 'Zé', fala: 'fiquei cinco anos longe de tudo isso' }); A(/de volta/.test(pr.principal));
pr = L.principal({ dica: 'Retorno do Fulano ao YouTube', fala: noticia }); A.equal(pr.qs[0].busca, 'Retorno Fulano YouTube');
pr = L.principal({ fala: noticia }); A.equal(pr.principal, ''); A(pr.qs.length >= 3);
const rt = 'ABERTURA\nFala 1 (0:00 – 0:15):\nOi gente\n\nNarração 1:\nFala aí, pessoal.\nTudo bem?\n\nNarração 2: na mesma linha\n\nTÍTULOS\n1. Um';
const nn = L.narracoes(rt); A.deepEqual(nn.map(x => [x.nome, x.x]), [['Narração 1', 'Fala aí, pessoal.\nTudo bem?'], ['Narração 2', 'na mesma linha']]); A(nn.every(x => rt.slice(x.i, x.f) === x.x)); A.deepEqual(L.narracoes(''), []);
const fo = [{ u: 'a', k: 'Matéria', t: 'Ponte do Rio Claro é interditada pela Defesa Civil', a: [0, 1], d: 2e9 }, { u: 'b', k: 'Matéria', t: 'Defesa Civil: ponte do Rio Claro interditada', a: [0], d: 2e9 }, { u: 'c', k: 'Matéria', t: 'Receita de bolo de milho', a: [2], d: 1e9 }, ...[1, 2, 3].map(i => ({ u: 'v' + i, k: 'Vídeo', t: 'Vídeo ' + ['azul', 'verde', 'rosa'][i - 1] + ' qualquer' + i, a: [1], d: 1e9 }))];
const me = L.melhores(fo, 'Interditada a ponte do Rio Claro'); console.log(me); A.equal(me[0].u, 'a'); A(!me.some(x => x.u === 'b')); A.equal(me.length, 1); A.equal(L.melhores(fo.slice(3), 'outra coisa').length, 2);
console.log('lógica ok');
