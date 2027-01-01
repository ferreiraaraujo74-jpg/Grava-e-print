/* Parte que entende a transcrição. Não depende da tela, para poder ser testada sozinha. */
(function (G) {
  'use strict';
  const VAZIAS = new Set(('a o as os ao aos à às um uma uns umas de do da dos das em no na nos nas por pelo pela pelos pelas para pra pro pras pros com sem sob sobre entre até ate desde contra ' +
    'e ou mas que se como quando onde porque porquê por quê quem qual quais quanto quanta quantos quantas cujo cuja eu tu ele ela eles elas nós nos vós você vocês voces voce me te lhe lhes meu minha meus minhas teu tua seu sua seus suas nosso nossa nossos nossas ' +
    'dele dela deles delas nele nela neles nelas este esta estes estas esse essa esses essas aquele aquela aqueles aquelas isto isso aquilo nisso nisto disso disto desse dessa desses dessas deste desta nesse nessa nesses nessas neste nesta daquele daquela naquele naquela aí ai ali aqui lá la cá já ja não nao sim também tambem só so mais menos muito muita muitos muitas pouco pouca poucos poucas bem mal tão tao tanto tanta assim então entao agora hoje ontem amanhã depois antes sempre nunca ainda logo ' +
    'ser é era eram foi foram fui seja sejam sendo sido são sao sou somos será serão seria estar está estão estava estavam esteve tô to tá ta tão estou estamos esteja ter tem têm tinha tinham teve tive temos tenho tenha terá teria haver há houve havia ir vai vão vou vamos ia iam indo fazer faz fez fazem fazendo feito fazia faço dizer diz disse disseram dizendo dito digo falar fala falou falando falaram falado falo ver vê viu vendo visto vejo veja dar dá deu dando dado poder pode podem podia pôde posso possa querer quer quero querem queria saber sabe sei sabia ficar fica ficou ficam ficando achar acha acho achei passar passa passou passando chegar chega chegou colocar coloca colocou deixar deixa deixou olhar olha olhe pegar pega pegou começar começa começou acontecer acontece aconteceu acontecendo precisa precisam preciso mostrar mostra mostrou tomar entender entende entendeu gostar gosta ' +
    'gente cara galera pessoal coisa coisas negócio tipo né ne tá ok beleza bom boa bons boas dia dias vez vezes ano anos mês meses semana semanas hora horas minuto minutos segundo segundos tempo todo toda todos todas tudo nada algo alguém alguem ninguém ninguem algum alguma alguns algumas nenhum nenhuma cada outro outra outros outras mesmo mesma mesmos mesmas próprio própria certo certa verdade realmente exatamente simplesmente enfim aliás ah oh eh ó hum uhum opa oi olá tchau obrigado obrigada valeu ' +
    'vídeo video vídeos videos canal inscreva inscrever inscreve inscrito inscritos like curtir curte curta comentário comentários comenta comentar compartilha sininho link descrição música musica aplausos risadas ' +
    'um dois duas três quatro cinco seis sete oito nove dez cem mil milhão milhões bilhão bilhões primeiro primeira segunda terceiro último última grande grandes pequeno novo nova novos novas parte partes lado forma maneira jeito caso ponto questão exemplo lugar pessoa pessoas mundo vida homem mulher senhor senhora porém portanto enquanto embora apesar através durante dentro fora cima baixo perto longe qualquer quaisquer talvez quase apenas inclusive').split(/\s+/));
  const LIGA = new Set(['de', 'da', 'do', 'das', 'dos', 'e']);
  const ehLiga = (p) => LIGA.has(p) && p !== 'e';
  const TOK = /[\p{L}\p{N}][\p{L}\p{N}'’-]*/gu;
  const maiuscula = (p) => /^\p{Lu}/u.test(p);
  const vazia = (p) => VAZIAS.has(p.toLowerCase());

  function segundos(t) {
    return t.split(':').reduce((s, x) => s * 60 + parseInt(x, 10), 0);
  }
  function relogio(s) {
    s = Math.max(0, Math.round(s));
    const h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60, r = String(s % 60).padStart(2, '0');
    return h ? h + ':' + String(m).padStart(2, '0') + ':' + r : m + ':' + r;
  }

  /** Separa a transcrição em trechos { t: segundo ou null, x: texto }. Aceita texto corrido, cópia do YouTube e legenda SRT/VTT. */
  function ler(bruto) {
    const saida = [];
    let t = null;
    const H = '(?:\\d{1,2}:)?\\d{1,2}:\\d{2}';
    const linhas = String(bruto).replace(/\r/g, '').split('\n');
    for (let i = 0; i < linhas.length; i++) {
      let l = linhas[i].trim();
      if (!l || /^WEBVTT/.test(l) || /^(transcrição|transcript)$/i.test(l)) continue;
      const srt = l.match(new RegExp('^(' + H + ')[.,]\\d+\\s*-->'));
      if (srt) { t = segundos(srt[1]); continue; }
      if (/^\d+$/.test(l) && /-->/.test(linhas[i + 1] || '')) continue;
      const m = l.match(new RegExp('^[\\[(]?(' + H + ')(?:[.,]\\d+)?[\\])]?(?:\\s*[-–]\\s*' + H + ')?\\s*[-–:]?\\s*'));
      if (m) { t = segundos(m[1]); l = l.slice(m[0].length); }
      // o YouTube repete o tempo por extenso: "1 minuto e 5 segundos"
      l = l.replace(/^(?:\d+\s*(?:horas?|minutos?|segundos?)(?:(?:\s*,\s*|\s+e\s+)(?=\d))?)+(?=$|\p{L})/iu, (x) => {
        // só apaga se for mesmo o tempo daquela linha; "20 minutos depois" continua na fala
        const n = (u) => parseInt((x.match(new RegExp('(\\d+)\\s*' + u, 'i')) || [0, 0])[1], 10);
        return t !== null && n('hora') * 3600 + n('minuto') * 60 + n('segundo') === t ? '' : x;
      });
      l = l.replace(/<[^>]+>/g, '').replace(/\[[^\]]{1,30}\]/g, ' ').replace(/^>+\s*/, '').replace(/\s+/g, ' ').trim();
      if (l) saida.push({ t, x: l });
    }
    return saida;
  }

  function dividir(toks, n) {
    const r = [];
    for (let i = 0; i < toks.length; i += n) r.push(toks.slice(i, i + n));
    return r;
  }
  const mais = (m, k, n) => m.set(k, (m.get(k) || 0) + n);

  /** Monta até 5 pesquisas a partir do texto, sem IA. Devolve [{ assunto, busca }]. */
  function assuntos(texto, max) {
    max = max || 5;
    texto = String(texto).replace(/\s+/g, ' ').trim();
    const letras = texto.match(/\p{L}/gu) || [];
    const altas = texto.match(/\p{Lu}/gu) || [];
    if (letras.length && altas.length / letras.length > 0.5) texto = texto.toLowerCase();

    // 1. nomes próprios
    const soltos = new Map(), meio = new Set(), minus = new Set();
    for (const frase of texto.split(/[.!?…:;"“”]+\s*/)) {
      const pedacos = frase.split(/[,()]+/);
      pedacos.forEach((ped, ip) => {
        const ts = ped.match(TOK) || [];
        for (let i = 0; i < ts.length; i++) {
          if (!maiuscula(ts[i])) { minus.add(ts[i]); continue; }
          if (vazia(ts[i])) continue;
          let j = i + 1;
          while (j < ts.length && ((maiuscula(ts[j]) && !vazia(ts[j])) || (LIGA.has(ts[j]) && ts[j] !== 'e' && j + 1 < ts.length && maiuscula(ts[j + 1]) && !vazia(ts[j + 1])))) j++;
          const nome = ts.slice(i, j).join(' ');
          const inicio = i === 0 && ip === 0;
          if (!inicio || j - i > 1) meio.add(nome);
          if (nome.length > 2 || /^\p{Lu}{2}$/u.test(nome)) mais(soltos, nome, 1);
          i = j - 1;
        }
      });
    }
    for (const n of [...soltos.keys()]) if (!n.includes(' ') && (!meio.has(n) || minus.has(n.toLowerCase()))) soltos.delete(n);
    // "Silva" soma com "João Silva"
    const nomes = new Map([...soltos].sort((a, b) => b[1] - a[1]));
    for (const n of [...nomes.keys()]) {
      const maior = [...nomes.keys()].filter((k) => k !== n && (' ' + k + ' ').includes(' ' + n + ' ')).sort((a, b) => nomes.get(b) - nomes.get(a))[0];
      if (maior) { mais(nomes, maior, nomes.get(n)); nomes.delete(n); }
    }

    // 2. palavras e expressões que se repetem
    const toks = (texto.match(TOK) || []).map((x) => x.toLowerCase());
    const dosNomes = new Set([...nomes.keys()].flatMap((n) => n.toLowerCase().split(' ')));
    const boa = (p) => p && p.length > 2 && !VAZIAS.has(p) && !/^\d+$/.test(p);
    const uma = new Map(), exp = new Map();
    for (let i = 0; i < toks.length; i++) {
      const a = toks[i], b = toks[i + 1], c = toks[i + 2];
      if (!boa(a)) continue;
      if (a.length > 3 && !dosNomes.has(a)) mais(uma, a, 1);
      if (boa(b) && a !== b) mais(exp, a + ' ' + b, 1);
      else if (b && ehLiga(b) && boa(c) && a !== c) mais(exp, a + ' ' + b + ' ' + c, 1);
    }

    const cand = [];
    for (const [n, q] of nomes) cand.push({ x: n, p: q * (n.includes(' ') ? 2.2 : 1.6), nome: true });
    for (const [n, q] of exp) if (q > 1 && !n.split(' ').every((w) => dosNomes.has(w) || LIGA.has(w))) cand.push({ x: n, p: q * 1.8 });
    for (const [n, q] of uma) if (q > 1 || cand.length < 2) cand.push({ x: n, p: q * (n.length > 6 ? 0.9 : 0.7) });
    cand.sort((a, b) => b.p - a.p);
    const top = cand.slice(0, 40);

    // 3. junta cada assunto com o que mais aparece perto dele
    const blocos = dividir(toks, 40).map((b) => ' ' + b.join(' ') + ' ');
    const em = new Map(top.map((c) => [c, new Set(blocos.map((b, i) => (b.includes(' ' + c.x.toLowerCase() + ' ') ? i : -1)).filter((i) => i >= 0))]));
    const conj = (x) => new Set(x.toLowerCase().split(' ').filter((w) => !LIGA.has(w)));
    const comum = (a, b) => [...conj(a)].filter((w) => conj(b).has(w)).length;
    const saida = [], usados = new Map();
    for (const c of top) {
      if (saida.length >= max) break;
      if (saida.some((s) => comum(s.assunto, c.x) >= Math.min(conj(s.assunto).size, conj(c.x).size))) continue;
      let par = null, melhor = 0;
      for (const d of top) {
        if (d === c || comum(c.x, d.x)) continue;
        const juntos = [...em.get(c)].filter((i) => em.get(d).has(i)).length;
        const nota = juntos * d.p * (d.nome && c.nome ? 0.9 : 1) / (1 + (usados.get(d.x) || 0));
        if (nota > melhor) { melhor = nota; par = d; }
      }
      const busca = par ? c.x + ' ' + par.x : c.x;
      const repetida = saida.some((s) => comum(s.busca, busca) / conj(busca).size > 0.7);
      if (repetida) continue;
      if (par) mais(usados, par.x, 1);
      saida.push({ assunto: c.x, busca });
    }
    return saida;
  }

  /** Junta trechos em falas completas ({ t, fim, x }) que falam de um assunto. */
  function falas(trechos, assunto, quantas) {
    const alvo = new Set((assunto.toLowerCase().match(TOK) || []).filter((w) => !vazia(w)));
    const propaganda = /cupom|patrocinad|patrocínio|link na descri|publicidade|se inscrev/i;
    const grupos = [];
    let g = null;
    for (let i = 0; i < trechos.length; i++) {
      const s = trechos[i];
      if (propaganda.test(s.x)) { if (g) grupos.push(g); g = null; continue; }
      if (!g) g = { t: s.t, fim: null, x: '' };
      g.x += (g.x ? ' ' : '') + s.x;
      g.fim = trechos[i + 1] ? trechos[i + 1].t : s.t;
      const n = g.x.split(' ').length;
      if ((n > 25 && /[.!?…]$/.test(s.x)) || n > 70) { grupos.push(g); g = null; }
    }
    if (g) grupos.push(g);
    return grupos.map((q, i) => ({ q, i, n: new Set((q.x.toLowerCase().match(TOK) || []).filter((w) => alvo.has(w))).size }))
      .filter((z) => z.n).sort((a, b) => b.n - a.n || a.i - b.i).slice(0, quantas || 2).map((z) => z.q);
  }

  function idVideo(t) {
    const m = String(t).match(/(?:youtube\.com\/(?:watch\?(?:[^\s#]*&)?v=|shorts\/|live\/|embed\/)|youtu\.be\/)([\w-]{11})/i);
    return m ? m[1] : null;
  }

  const limpar = (t) => String(t || '').replace(/#\S+|https?:\S+/g, ' ').replace(/[^\p{L}\p{N}\s.,:%$'’-]/gu, ' ').replace(/\s+/g, ' ').trim();
  const curta = (t, n) => (limpar(t).match(TOK) || []).filter((w) => !vazia(w)).slice(0, n || 5).join(' ');
  const VOLTA_TITULO = /(?:^|[^\p{L}])(?:voltei|retornei|(?:estou|estamos|tô|to) de volta|meu retorno|(?:de volta|retorno|volta|voltando) (?:ao|no|pro|para o) (?:youtube|canal))(?![\p{L}])/iu;
  const VOLTA_FALA = /(?:depois de|após|há|faz|fiquei|passei|são)\s+(?:\S+\s+){0,3}(?:anos?|meses)\s+(?:\S+\s+){0,4}(?:sem postar|sem gravar|longe|fora|sumid|parad|afastad)|(?:voltei|voltar|voltando|de volta)\s+(?:ao|no|pro|para o)\s+(?:youtube|canal)/iu;

  function tempoFora(dias) {
    const a = Math.floor(dias / 365), m = Math.round(dias / 30);
    return a >= 1 ? a + (a === 1 ? ' ano' : ' anos') : m + ' meses';
  }

  /** O fato principal muitas vezes não é dito no vídeo. Aqui ele sai do título, do canal e do histórico; a fala só completa.
      d: { dica, titulo, canal, desc, fala, dias } → { principal, porque, qs } */
  function principal(d) {
    const canal = limpar(d.canal), titulo = limpar(d.titulo), fala = d.fala || '', qs = [];
    const por = (b) => { b = (b || '').trim(); if (b && !qs.some((q) => q.busca.toLowerCase() === b.toLowerCase())) qs.push({ assunto: b, busca: b }); };
    let p = '', porque = '';
    const fora = d.dias >= 180, volta = canal && (fora || VOLTA_TITULO.test(d.titulo || '') || VOLTA_FALA.test(fala));
    if (d.dica && d.dica.trim()) { p = d.dica.trim(); porque = 'Você escreveu.'; por(curta(p, 6)); }
    if (volta) {
      if (!p) {
        p = canal + ' está de volta ao YouTube' + (fora ? ' depois de ' + tempoFora(d.dias) : '');
        porque = fora ? 'O vídeo anterior que ainda aparece no canal foi publicado ' + tempoFora(d.dias) + ' antes.' : 'O título ou a fala indica um retorno.';
      }
      por(canal + ' volta YouTube'); por(canal);
    }
    if (titulo) {
      if (!p) { p = titulo; porque = 'É o título do vídeo.'; }
      const c = curta(titulo, 5); por(c.split(' ').length < 3 && canal ? canal + ' ' + c : c);
    }
    if (canal && !volta) por(canal);
    const resto = fala ? assuntos(fala, qs.length ? 2 : 5) : titulo ? assuntos(titulo + '. ' + limpar(d.desc), 2) : [];
    resto.forEach((q) => por(q.busca));
    return { principal: p, porque, qs: qs.slice(0, 5) };
  }

  const CAB = /^(?:(Narração(?: \d+)?)[ \t]*:|Fala \d+|ABERTURA|PARTE \d+|FECHAMENTO|FINAL|T[ÍI]TULOS?\b|DESCRIÇÃO|HASHTAGS|FONTES|ASSUNTO\b)/;
  /** Acha as narrações dentro do roteiro: [{ nome, i, f, x }], com i e f marcando o texto sem o cabeçalho. */
  function narracoes(rot) {
    const r = []; let pos = 0, n = null;
    const fecha = (fim) => { if (!n) return; const x = rot.slice(n.i, fim), a = x.length - x.trimStart().length, t = x.trim(); if (t) r.push({ nome: n.nome, i: n.i + a, f: n.i + a + t.length, x: t }); n = null; };
    for (const l of rot.split('\n')) {
      const m = l.match(CAB);
      if (m) { fecha(pos); if (m[1]) n = { nome: m[1], i: pos + m[0].length }; }
      pos += l.length + 1;
    }
    fecha(rot.length);
    return r;
  }

  const pal = (t) => new Set((String(t).toLowerCase().match(TOK) || []).filter((w) => w.length > 2 && !vazia(w)));
  function parecidos(a, b) {
    const x = pal(a), y = pal(b), c = [...x].filter((w) => y.has(w)).length;
    return c / (Math.min(x.size, y.size) || 1);
  }
  /** Escolhe as melhores fontes sem IA: combina com o assunto, aparece em mais pesquisas, é recente e não repete outra. */
  function melhores(l, assunto, max) {
    const alvo = pal(assunto), novo = Math.max(0, ...l.map((x) => x.d || 0)), r = [], por = {};
    const nota = (x) => { const t = pal(x.t), c = [...alvo].filter((w) => t.has(w)).length; return { c, n: c * 3 + x.a.length * 2 + (x.lida ? 3 : 0) + (x.d ? Math.max(0, 2 - (novo - x.d) / 6048e5) : 0) }; };
    const o = l.map((x) => ({ x, ...nota(x) })).sort((a, b) => b.n - a.n), tem = o.some((z) => z.c);
    for (const { x, c } of o) {
      if (tem && !c && !x.lida) continue; // só cita outra coisa
      if (r.length >= (max || 6)) break;
      if (r.some((y) => parecidos(x.t, y.t) >= 0.7) || (por[x.k] || 0) >= (x.k === 'Vídeo' ? 2 : 5)) continue;
      por[x.k] = (por[x.k] || 0) + 1;
      r.push({ u: x.u, t: x.t, p: x.lida ? 'Você já guardou o texto.' : c > 1 ? 'Combina com o assunto principal.' : x.a.length > 1 ? 'Apareceu em ' + x.a.length + ' pesquisas.' : c ? 'Cita o assunto principal.' : 'Veio da sua pesquisa. Confira se é do mesmo assunto.' });
    }
    return r.map(({ u, p }) => ({ u, p }));
  }

  G.Logica = { narracoes, melhores, parecidos, ler, assuntos, principal, tempoFora, falas, idVideo, relogio };
  if (typeof module !== 'undefined') module.exports = G.Logica;
})(typeof window === 'undefined' ? globalThis : window);
