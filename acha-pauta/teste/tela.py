# Abre a tela num navegador com respostas de mentira e passa por todas as etapas.
import json, pathlib, sys
from playwright.sync_api import sync_playwright
R = pathlib.Path(__file__).resolve().parent.parent
RSS = '<?xml version="1.0"?><rss><channel>' + ''.join(f'<item><title>Ponte interditada {i} &lt;b&gt; - Jornal {i}</title><link>https://news.google.com/rss/articles/{i}</link><pubDate>Thu, 31 Dec 2026 10:0{i}:00 GMT</pubDate><source url="https://x.com">Jornal {i}</source></item>' for i in range(4)) + '</channel></rss>'
VID = json.dumps({'items': [{'id': {'videoId': f'abcdefghij{i}'}, 'snippet': {'title': f'V&#39;ídeo {i}', 'channelTitle': 'Canal', 'publishedAt': '2026-12-30T00:00:00Z'}} for i in range(3)]})
MOD = json.dumps({'models': [{'name': 'models/' + n, 'supportedGenerationMethods': ['generateContent']} for n in ['gemini-3.5-flash', 'gemini-3.8-flash', 'gemini-3.8-flash-image', 'gemini-3.5-flash-lite']]})
PONTE = '''window.M={k:{},d:{},ped:[],cop:'',rec:''};window.Ponte={temChave:k=>!!M.k[k],guardarChave:(k,v)=>{M.k[k]=v.trim()},ler:k=>M.d[k]||'',gravar:(k,v)=>{M.d[k]=v},recebido:()=>{const r=M.rec;M.rec='';return r},copiar:t=>{M.cop=t},compartilhar(){},abrir:u=>{M.ab=u},
pedir(id,u,c,k){M.ped.push([u,c,k]);let s=200,r='{}';if(u.includes('news.google'))r=RSS;else if(u.includes('/search?'))r=VID;else if(u.includes('oembed'))r='{"title":"Ponte do Rio Claro fechada"}';else if(u.includes('models?'))r=MOD;
else if(u.includes('3.8-flash:'))s=503;else if(u.includes(':generate'))r=JSON.stringify({candidates:[{content:{parts:[{text:c.includes('responseSchema')?'[{"assunto":"Ponte","busca":"ponte Rio Claro interdição"}]':'Narração 1:\\nOlá'}]}}]});setTimeout(()=>resposta(id,s,r),20)}};'''
TR = '0:00\nA prefeitura de Campo Azul anunciou o fechamento da ponte do Rio Claro.\n0:07\nSegundo o prefeito Marcos Tavares, a ponte do Rio Claro tem rachaduras graves.\n0:15\nA Defesa Civil vistoriou a ponte e pediu a interdição imediata. A Defesa Civil manteve a interdição.'
with sync_playwright() as p:
    b = p.chromium.launch(); g = b.new_page(viewport={'width': 390, 'height': 800}); erros = []
    g.on('pageerror', lambda e: erros.append(str(e))); g.on('dialog', lambda d: d.accept())
    g.add_init_script(f'const RSS={json.dumps(RSS)},VID={json.dumps(VID)},MOD={json.dumps(MOD)};' + PONTE)
    g.goto((R / 'app/src/main/assets/index.html').as_uri())
    foto = lambda n: g.screenshot(path=f'/tmp/ap-{n}.png') if len(sys.argv) > 1 else None
    larga = lambda: g.evaluate('document.documentElement.scrollWidth<=innerWidth')
    g.click('#achar'); assert 'Cole a transcrição' in g.inner_text('#erro')
    g.fill('#tr', TR); foto(1); g.click('#achar'); g.wait_for_selector('#t2:visible'); foto(2); assert g.locator('#qs input').count() >= 3 and larga()
    g.click('#buscar'); g.wait_for_selector('#t3:visible'); assert g.locator('.it').count() == 4, g.inner_text('#lista')
    assert g.locator('.it b').first.inner_text().endswith('<b>'); foto(3); assert larga()
    g.click('#abv'); assert 'chave gratuita' in g.inner_text('#lista')
    g.click('#abm'); g.check('#c0'); g.click('#cpf'); assert 'Jornal' in g.evaluate('M.cop')
    g.click('#irrot'); g.click('#gerar'); g.wait_for_selector('#erro:visible'); assert 'Gemini' in g.inner_text('#erro')
    g.click('#modelo'); m = g.input_value('#rot'); print(m); assert 'Fala 1 (0:' in m and 'FONTES' in m; foto(4)
    g.click('#bcfg'); foto(5)
    g.fill('#ky', 'a'); g.click('[data-sv=youtube]'); g.wait_for_selector('#ey.ok'); g.wait_for_timeout(100)
    g.fill('#kg', 'b'); g.click('[data-sv=gemini]'); g.wait_for_selector('#eg.ok'); g.wait_for_timeout(100); g.click('#fcfg')
    g.click('#gerar'); g.wait_for_function("document.getElementById('rot').value.startsWith('Narração 1')"); assert 'FONTES' in g.input_value('#rot')
    g.click('nav [data-t="2"]'); g.click('#ia'); g.wait_for_function("document.querySelectorAll('#qs input').length===1")
    g.click('#buscar'); g.wait_for_selector('#t3:visible'); assert g.locator('.it').count() == 3 and "V'ídeo" in g.inner_text('#lista')
    assert g.evaluate("JSON.parse(M.d.gasto).n") == 1
    assert not g.evaluate("M.ped.some(p=>/[?&]key=/.test(p[0])||(p[2]&&!p[0].includes('googleapis.com')))")
    g.evaluate("M.rec='Veja https://youtu.be/abcdefghijk?si=1';chegou()"); assert g.input_value('#link').endswith('abcdefghijk') and g.input_value('#tr') == ''
    assert g.locator('#salvos .q').count() == 1
    g.click('#achar'); g.wait_for_selector('#t2:visible'); assert 'Ponte do Rio Claro' in g.locator('#qs input').first.input_value()
    assert g.evaluate('voltar()') and g.is_visible('#t1') and not g.evaluate('voltar()')
    assert not erros, erros; print('tela ok'); b.close()
