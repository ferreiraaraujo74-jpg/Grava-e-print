# Abre a tela num navegador com respostas de mentira e passa por todas as etapas.
import json, pathlib, sys
from playwright.sync_api import sync_playwright
R = pathlib.Path(__file__).resolve().parent.parent
RSS = '<?xml version="1.0"?><rss><channel>' + ''.join(f'<item><title>Ponte interditada {i} &lt;b&gt; - Jornal {i}</title><link>https://news.google.com/rss/articles/{i}</link><pubDate>Thu, 31 Dec 2026 10:0{i}:00 GMT</pubDate><source url="https://x.com">Jornal {i}</source></item>' for i in range(4)) + '</channel></rss>'
VID = json.dumps({'items': [{'id': {'videoId': f'abcdefghij{i}'}, 'snippet': {'title': f'V&#39;ídeo {i}', 'channelTitle': 'Canal', 'publishedAt': '2026-12-30T00:00:00Z'}} for i in range(3)]})
MOD = json.dumps({'models': [{'name': 'models/' + n, 'supportedGenerationMethods': ['generateContent']} for n in ['gemini-3.5-flash', 'gemini-3.8-flash', 'gemini-3.8-flash-image', 'gemini-3.5-flash-lite']]})
PONTE = '''window.M={k:{},d:{},ped:[],cop:'',rec:''};window.Ponte={temChave:k=>!!M.k[k],guardarChave:(k,v)=>{M.k[k]=v.trim()},ler:k=>M.d[k]||'',gravar:(k,v)=>{M.d[k]=v},recebido:()=>{const r=M.rec;M.rec='';return r},copiar:t=>{M.cop=t},compartilhar(){},abrir:u=>{M.ab=u},lerMateria:u=>{M.lm=u},escolherImagem(){imagemEscolhida('UFJJTlQ=')},escolherVideo(){arquivoEscolhido('meu video.mp4')},enviarVideo(id){progresso(40);M.pc=document.getElementById('tudo').textContent;setTimeout(()=>resposta(id,M.falha?0:200,M.falha?'envio: caiu':'{"file":{"name":"files/x","uri":"https://g/files/x","mimeType":"video/mp4","state":"ACTIVE"}}'),20)},
pedir(id,u,c,k){M.ped.push([u,c,k]);let s=200,r='{}';if(u.includes('news.google'))r=RSS;else if(u.includes('/search?'))r=VID;else if(u.includes('oembed'))r=M.oe||'{"title":"Ponte do Rio Claro fechada","author_name":"Jornal Tal"}';else if(u.includes('i.ytimg'))r='QUJD';else if(u.includes('/videos?'))r=M.vid||'{}';else if(u.includes('playlistItems'))r='{"items":[{"contentDetails":{"videoPublishedAt":"2026-12-31T10:00:00Z"}},{"contentDetails":{"videoPublishedAt":"2021-06-01T10:00:00Z"}}]}';else if(u.includes('models?'))r=MOD;
else if(u.includes('3.8-flash:'))s=503;else if(u.includes(':generate'))r=JSON.stringify({candidates:[{content:{parts:[{text:c.includes('Reescreva S')?'Narração 1:\\nTexto **novo** curto':c.includes('Escolha de 4')?(M.nada?'[]':'[{"n":2,"por_que":"Confirma o fato."},{"n":99,"por_que":"x"}]'):c.includes('textos para postar')?PAC:c.includes('ASSUNTO PRINCIPAL')?PRI:c.includes('Assista ao')?CEN:c.includes('Transcreva')?'0:05 fala da IA sobre a ponte':c.includes('afirma')&&c.includes('situacao')?CK:c.includes('responseSchema')?'[{"assunto":"Ponte","busca":"ponte Rio Claro interdição"}]':'Narração 1:\\nOlá'}]}}]});setTimeout(()=>resposta(id,s,r),20)}};'''
CEN = json.dumps({'resumo': 'Uma ponte interditada.', 'pessoas': ['Prefeito'], 'cenas': [{'inicio': '0:03', 'descricao': 'Ponte com grades'}], 'textos': [{'tempo': '0:04', 'texto': '<i>INTERDITADA</i>'}], 'momentos': [{'inicio': '0:07', 'fim': '0:15', 'por_que': 'Fala forte'}], 'buscas': ['ponte interditada', 'rachadura ponte']})
CK = json.dumps([{'afirmacao': 'A ponte fechou', 'situacao': 'confirmado', 'por_que': 'O jornal diz o mesmo.', 'fontes': [1]}, {'afirmacao': 'Custa 12 milhões', 'situacao': 'confirmado', 'por_que': 'Sem fonte.', 'fontes': [99]}])
PRI = json.dumps({'principal': 'Zé Exemplo voltou ao YouTube', 'certeza': 'media', 'por_que': 'Saiu do título.', 'buscas': ['ponte interditada']})
PAC = json.dumps({'capa': ['ELE VOLTOU'], 'redes': [{'rede': n, 'titulo': 'Ele voltou' if n in ('YouTube', 'Shorts') else '', 'texto': '<b>Texto</b> ' + n, 'hashtags': '#a #b'} for n in ('Shorts', 'YouTube', 'TikTok', 'Instagram', 'Facebook', 'Kwai', 'WhatsApp')]})
TR = '0:00\nA prefeitura de Campo Azul anunciou o fechamento da ponte do Rio Claro.\n0:07\nSegundo o prefeito Marcos Tavares, a ponte do Rio Claro tem rachaduras graves.\n0:15\nA Defesa Civil vistoriou a ponte e pediu a interdição imediata. A Defesa Civil manteve a interdição.'
with sync_playwright() as p:
    b = p.chromium.launch(); g = b.new_page(viewport={'width': 390, 'height': 800}); erros = []
    g.on('pageerror', lambda e: erros.append(str(e))); g.on('dialog', lambda d: d.accept())
    g.add_init_script(f'const RSS={json.dumps(RSS)},VID={json.dumps(VID)},MOD={json.dumps(MOD)},CEN={json.dumps(CEN)},CK={json.dumps(CK)},PRI={json.dumps(PRI)},PAC={json.dumps(PAC)};' + PONTE)
    g.goto((R / 'app/src/main/assets/index.html').as_uri())
    foto = lambda n: g.screenshot(path=f'/tmp/ap-{n}.png') if len(sys.argv) > 1 else None
    larga = lambda: g.evaluate('document.documentElement.scrollWidth<=innerWidth')
    g.click('#achar'); assert 'cole a transcrição' in g.inner_text('#erro')
    g.fill('#tr', TR); foto(1); g.click('#achar'); g.wait_for_selector('#t2:visible'); foto(2); assert g.locator('#qs input').count() >= 3 and larga()
    g.click('#buscar'); g.wait_for_selector('#t3:visible'); assert g.locator('.it').count() == 4, g.inner_text('#lista')
    assert g.locator('.it b').first.inner_text().endswith('<b>'); foto(3); assert larga()
    g.click('#abv'); assert 'chave gratuita' in g.inner_text('#lista')
    g.click('#abm'); g.check('#c0'); g.click('#cpf'); assert 'Jornal' in g.evaluate('M.cop')
    g.click('#irrot'); g.click('#gerar'); g.wait_for_selector('#erro:visible'); assert 'Gemini' in g.inner_text('#erro') and g.is_visible('#k4 #kq') and g.inner_text('#bcfg') == 'Pôr a chave'
    g.click('#modelo'); m = g.input_value('#rot'); print(m); assert 'Fala 1 (0:' in m and 'FONTES' in m; foto(4)
    g.click('#bcfg'); foto(5)
    g.fill('#ky', 'a'); g.click('[data-sv=youtube]'); g.wait_for_selector('#ey.ok'); g.wait_for_timeout(100)
    g.fill('#kg', 'b'); g.click('#t5 [data-sv=gemini]'); g.wait_for_selector('#eg.ok'); g.wait_for_timeout(100); g.click('#fcfg')
    g.click('#gerar'); g.wait_for_function("document.getElementById('rot').value.startsWith('Narração 1')"); assert 'FONTES' in g.input_value('#rot')
    g.click('nav [data-t="2"]'); g.click('#ia'); g.wait_for_function("document.querySelectorAll('#qs input').length===1")
    g.click('#buscar'); g.wait_for_selector('#t3:visible'); assert g.locator('.it').count() == 3 and "V'ídeo" in g.inner_text('#lista')
    assert g.evaluate("JSON.parse(M.d.gasto).n") == 1
    assert not g.evaluate("M.ped.some(p=>/[?&]key=/.test(p[0])||(p[2]&&!p[0].includes('googleapis.com')))")
    g.evaluate("M.rec='Veja https://youtu.be/abcdefghijk?si=1';chegou()"); assert g.input_value('#link').endswith('abcdefghijk') and g.input_value('#tr') == ''
    assert g.locator('#salvos .q').count() == 1
    g.click('#achar'); g.wait_for_selector('#t2:visible'); assert g.input_value('#principal') == 'Zé Exemplo voltou ao YouTube' and 'Jornal Tal' in g.inner_text('#origem')
    assert g.evaluate('voltar()') and g.is_visible('#t1') and not g.evaluate('voltar()')
    # análise do vídeo por link
    g.fill('#link', 'https://youtu.be/abcdefghijk'); g.click('#tudo'); g.wait_for_selector('#t2:visible'); assert g.input_value('#principal') == 'Zé Exemplo voltou ao YouTube'; n = g.evaluate("M.ped.filter(p=>p[1].includes('Assista ao')).length"); g.click('nav [data-t="1"]'); g.click('#tudo'); g.wait_for_selector('#t2:visible'); assert n == 2 and g.evaluate("M.ped.filter(p=>p[1].includes('Assista ao')).length") == n; g.click('nav [data-t="1"]'); g.wait_for_selector('#ctr'); assert '&lt;i&gt;INTERD' in g.inner_html('#cenas')
    c = json.loads(g.evaluate("M.ped.filter(p=>p[1].includes('Assista ao')).pop()[1]")); assert c['contents'][0]['parts'][0]['fileData'] == {'fileUri': 'https://www.youtube.com/watch?v=abcdefghijk'} and c['generationConfig']['mediaResolution'] == 'MEDIA_RESOLUTION_LOW'
    assert larga()
    g.click('#ctr'); g.wait_for_function("document.getElementById('tr').value.includes('fala da IA')")
    g.click('#achar'); g.wait_for_selector('#t2:visible'); assert g.locator('#qs input').first.input_value() == 'ponte interditada'
    g.click('#buscar'); g.wait_for_selector('#t3:visible'); g.click('#abm')
    g.click('#conf'); g.wait_for_selector('#erro:visible'); assert 'Marque' in g.inner_text('#erro')
    g.click('.it .lk >> nth=0'); u = g.evaluate('M.lm'); assert u.startswith('https://news')
    g.evaluate("materiaLida(M.lm,'texto da matéria '.repeat(20))"); assert g.locator('.it input').first.is_checked() and '60 palavras' in g.inner_text('.it')
    g.click('#conf'); g.wait_for_selector('.fato'); assert g.locator('.confirmado').count() == 1 and g.locator('.nao').count() == 1
    assert 'texto da matéria' in g.evaluate("M.ped.filter(p=>p[1].includes('situacao')).pop()[1]")
    assert larga()
    g.check('#c1'); assert 'mudaram' in g.inner_text('#fatos')
    g.click('#bcfg'); foto(3); g.fill('#est', 'fala aí meu povo'); g.click('#sest'); g.click('#fcfg'); g.click('#irrot'); g.click('#gerar'); g.wait_for_function("document.getElementById('rot').value.startsWith('Narração 1')")
    w = g.evaluate("M.ped.filter(p=>p[1].includes('roteiro de um')).pop()[1]"); assert all(x in w for x in ['meu povo', 'nao_encontrei: Custa', 'Ponte com grades', 'texto da matéria', 'feita por IA'])
    # arquivo do aparelho
    g.click('nav [data-t="1"]'); g.click('#novo'); assert g.inner_text('#cenas') == ''
    g.click('#ana'); assert 'meu video.mp4' in g.inner_text('#arqv'); foto(1); g.click('details summary >> nth=0'); g.select_option('#trq', '1'); foto(2); g.click('#tudo'); g.wait_for_selector('#t2:visible'); assert g.evaluate('M.pc') == 'Enviando 40%' and 'fala da IA' in g.evaluate('P.tr'); g.click('nav [data-t="1"]'); assert g.inner_text('#tudo').startswith('Assistir')
    c = json.loads(g.evaluate("M.ped.filter(p=>p[1].includes('Assista ao')).pop()[1]")); assert c['contents'][0]['parts'][0]['fileData'] == {'fileUri': 'https://g/files/x', 'mimeType': 'video/mp4'}
    g.evaluate('M.falha=1'); g.click('#ana'); g.click('#tudo'); g.wait_for_selector('#erro:visible'); assert 'parou: caiu' in g.inner_text('#erro')
    # dados da versão 1.0 continuam abrindo
    g.evaluate("carregar({id:5,link:'',tr:'antigo texto',titulo:'',desc:'',tags:'',qs:[],prazo:'30',v:[],m:[],sel:{},erros:{},notas:'',tipo:'react',dur:'15',rot:'velho'})"); [g.click(f'nav [data-t="{n}"]') for n in (2, 3, 4)]; assert g.input_value('#rot') == 'velho'
    # leitura do texto de uma matéria
    par = lambda n: f'<p>Parágrafo {n} da matéria com bastante texto para contar a história toda do caso, sem enrolar o leitor.</p>'
    g2 = b.new_page(); g2.set_content('<nav><p>' + 'menu ' * 60 + '</p></nav><article><h2>Título</h2>' + ''.join(map(par, range(5))) + '<p style="display:none">escondido para assinante</p><aside><p>' + 'anuncio ' * 30 + '</p></aside></article><footer><p>' + 'rodape ' * 40 + '</p></footer>')
    ex = g2.evaluate((R / 'app/src/main/assets/extrair.js').read_text()); assert 'Parágrafo 4' in ex and not any(x in ex for x in ['menu', 'anuncio', 'rodape', 'escondido']), ex
    # sem chave, o campo aparece na tela; com chave, some
    g.evaluate("Ponte.guardarChave('gemini','')"); g.click('nav [data-t="1"]'); g.click('#novo'); assert g.is_visible('#k1 #kq')
    g.click('nav [data-t="4"]'); assert g.is_visible('#k4 #kq') and larga()
    g.click('nav [data-t="2"]'); assert not g.is_visible('#kq')
    g.click('#bcfg'); g.click('nav [data-t="4"]')
    # roteiro sem vídeo, sem pauta e sem fonte
    g.click('#modelo'); assert 'Escreva o assunto' in g.inner_text('#erro')
    g.fill('#tema', 'Como lidar com a ansiedade'); g.click('#modelo'); m = g.input_value('#rot'); assert 'ASSUNTO: Como lidar' in m and 'PARTE 5' in m and 'FONTES' not in m
    g.fill('#kq', 'nova'); g.click('#kx [data-sv]'); g.wait_for_selector('#kx', state='hidden'); assert g.inner_text('#bcfg') == 'Ajustes' and g.evaluate('M.k.gemini') == 'nova'
    g.evaluate('M.ped=[]'); g.click('#gerar'); g.wait_for_function("document.getElementById('rot').value.startsWith('Narração 1')"); g.wait_for_timeout(50); foto(3)
    w = json.loads(g.evaluate("M.ped.filter(p=>p[1].includes('roteiro de um')).pop()[1]"))['contents'][0]['parts'][0]['text']; assert 'Como lidar' in w and '<material>' not in w and 'Não há matérias' in w and 'Fala N' not in w
    # só o vídeo: as fontes marcadas ficam de fora
    g.click('nav [data-t="1"]'); g.click('#novo'); g.fill('#tr', TR); g.click('#achar'); g.wait_for_selector('#t2:visible'); g.click('#buscar'); g.wait_for_selector('#t3:visible'); g.click('#abm'); g.check('#c0'); g.click('#irrot')
    g.select_option('#base', 'video'); g.click('#gerar'); g.wait_for_function("document.getElementById('rot').value.startsWith('Narração 1')"); assert 'FONTES' not in g.input_value('#rot')
    g.select_option('#base', 'tudo'); g.click('#gerar'); g.wait_for_function("document.getElementById('rot').value.includes('FONTES')")
    # o caso do retorno: o título e o histórico mandam, a fala completa
    g.evaluate("Ponte.guardarChave('gemini','');M.oe='{\"title\":\"As notícias da semana\",\"author_name\":\"Zé Exemplo\"}';M.vid=JSON.stringify({items:[{snippet:{title:'As notícias da semana',channelTitle:'Zé Exemplo',channelId:'UCabc',publishedAt:'2026-12-31T10:00:00Z'}}]})")
    g.click('nav [data-t="1"]'); g.click('#novo'); g.fill('#link', 'https://youtu.be/abcdefghijk'); g.fill('#tr', TR); g.click('#achar'); g.wait_for_selector('#t2:visible')
    assert g.input_value('#principal') == 'Zé Exemplo está de volta ao YouTube depois de 5 anos' and g.locator('#qs input').first.input_value() == 'Zé Exemplo volta YouTube'; g.wait_for_timeout(4100); assert larga()
    g.evaluate("Ponte.guardarChave('gemini','x');M.ped=[]"); g.click('nav [data-t="1"]'); g.click('details summary >> nth=0') if not g.is_visible('#pri') else None; g.click('#pri'); assert 'Imagem pronta' in g.inner_text('#prv'); g.evaluate("$('dica').scrollIntoView({block:'center'})"); g.click('#achar'); g.wait_for_selector('#t2:visible')
    c = json.loads(g.evaluate("M.ped.filter(p=>p[1].includes('ASSUNTO PRINCIPAL')).pop()[1]"))['contents'][0]['parts']; assert [x['inlineData']['data'] for x in c[:2]] == ['QUJD', 'UFJJTlQ='] and '5 anos' in c[2]['text'] and '<manchetes>' in c[2]['text'] and 'Canal: Zé' in c[2]['text']
    assert g.input_value('#principal') == 'Zé Exemplo voltou ao YouTube' and 'confira' in g.inner_text('#porque')
    g.fill('#principal', 'Retorno do Zé'); g.click('nav [data-t="4"]'); g.click('#gerar'); g.wait_for_function("document.getElementById('rot').value.startsWith('Narração 1')"); assert 'principal é: Retorno do Zé' in g.evaluate("M.ped.filter(p=>p[1].includes('roteiro de um')).pop()[1]")
    # só a frase da pessoa já basta
    g.evaluate("Ponte.guardarChave('gemini','')"); g.click('nav [data-t="1"]'); g.click('#novo'); g.fill('#dica', 'Fulano voltou ao YouTube'); g.click('#achar'); g.wait_for_selector('#t2:visible'); assert g.locator('#qs input').first.input_value().startswith('Fulano')
    # escolher as melhores fontes, sem IA e com IA
    g.evaluate("Ponte.guardarChave('gemini','')"); g.click('nav [data-t="1"]'); g.click('#novo'); g.fill('#tr', TR); g.click('#achar'); g.wait_for_selector('#t2:visible'); g.click('#buscar'); g.wait_for_selector('#t3:visible')
    g.click('#melh'); g.wait_for_function("Object.keys(P.sel).length>0"); assert g.evaluate("Object.keys(P.sel).length") <= 6 and g.inner_text('#filtro [aria-pressed=true]').startswith('Marcadas')
    g.evaluate("Ponte.guardarChave('gemini','x')"); g.click('#melh'); g.wait_for_function("Object.values(P.pq).includes('Confirma o fato.')"); assert g.evaluate("Object.keys(P.sel).length") == 1 and 'Confirma o fato.' in g.inner_text('#lista'); assert larga()
    g.evaluate('M.nada=1'); g.click('#melh'); g.wait_for_selector('#erro:visible'); assert 'nenhuma dessas' in g.inner_text('#erro') and g.evaluate("Object.keys(P.sel).length") == 1
    # refazer um pedaço e desfazer
    g.click('#irrot'); g.select_option('#tipo', 'narrado'); g.click('#modelo'); v = g.input_value('#rot'); assert g.locator('#ped option').count() == 7
    g.select_option('#ped', '1'); g.click('#ref'); g.wait_for_selector('#desf:visible'); n = g.input_value('#rot'); assert 'Texto novo curto' in n and n.count('Narração:') == v.count('Narração:') and n.index('Texto novo') > n.index('PARTE 1') and g.input_value('#ped') == '1'
    g.evaluate("$('ped').scrollIntoView()"); foto(1); assert larga()
    # textos para postar
    g.click('#pac'); g.wait_for_selector('#pacs details'); assert g.locator('#pacs summary').all_inner_texts() == ['Frases para a capa', 'YouTube', 'Shorts', 'TikTok', 'Instagram', 'Facebook', 'Kwai', 'WhatsApp']
    g.click('#pacs summary >> nth=1'); g.click('#pacs details >> nth=1 >> text=Copiar tudo'); k = g.evaluate('M.cop'); assert k.startswith('Ele voltou') and 'Fontes:' in k and '#a' in k; g.evaluate("$('pacs').scrollIntoView()"); g.wait_for_timeout(4200); foto(2); assert larga()
    g.click('#desf'); assert g.input_value('#rot') == v and not g.is_visible('#desf')
    g.fill('#rot', v + ' mudou'); assert 'mudou depois' in g.inner_text('#pacs')
    assert not erros, erros; print('tela ok'); b.close()
