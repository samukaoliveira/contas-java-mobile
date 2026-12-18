"""Smoke test da interface empacotada. Execute somente com a API descartável local."""
from base64 import b64decode
import json
from pathlib import Path
from playwright.sync_api import sync_playwright
from urllib.parse import urlparse
from zipfile import ZipFile
import os

build = Path(__file__).resolve().parents[1] / 'app/build/outputs/apk/pilot/app-pilot.apk'
origin = 'http://127.0.0.1:' + os.environ['SNFIN_TEST_PORT']
assert os.environ.get('SNFIN_TEST_DATABASE') == 'disposable'
errors = []
apk = ZipFile(build)

def handle(route):
    req = route.request
    assert req.url.startswith(origin + '/'), req.url
    path = urlparse(req.url).path
    if path.startswith('/api/'):
        route.continue_()
        return
    headers = {}
    if path in ('/', '/login'):
        name = 'android.html'
        headers['Content-Security-Policy'] = ("default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                                              "img-src 'self'; connect-src 'self' blob:; base-uri 'self'; form-action 'none'")
    elif path in ('/android.js', '/android.css'):
        name = path[1:]
    else:
        name = 'web' + path
    mime = {'js':'application/javascript','png':'image/png','css':'text/css','html':'text/html'}
    route.fulfill(body=apk.read('assets/' + name), content_type=mime[name.split('.')[-1]], headers=headers)

def check(label):
    page.wait_for_load_state('networkidle')
    assert not page.locator('.error-alert,.modal-error').count(), page.locator('[role=alert]').all_inner_texts()
    for width in (320, 360, 412, 768):
        page.set_viewport_size({'width':width, 'height':790})
        excess = page.evaluate('document.documentElement.scrollWidth - innerWidth')
        assert excess == 0, (label, width, excess)
    page.set_viewport_size({'width':360,'height':790})
    if os.environ.get('SNFIN_SCREENSHOTS') and label in [
            'Login e visão mensal', 'Novo lançamento', 'Lançamentos', 'Gerar relatório', 'Histórico de alterações']:
        folder = Path(os.environ['SNFIN_SCREENSHOTS'])
        folder.mkdir(parents=True, exist_ok=True)
        page.screenshot(path=str(folder / (label.split()[0] + '.png')))
    print('OK', label, flush=True)

def tab(index):
    page.locator('.main-nav button').nth(index).click()
    check(page.locator('h1').inner_text())

def save(**values):
    for name, value in values.items():
        field = page.locator('.modal-panel [name="'+name+'"]')
        if value == 'first-option':
            field.select_option(index=1)
        else:
            field.fill(value)
    page.locator('.modal-footer [type=submit]').click()
    page.locator('.modal-panel').wait_for(state='detached')
    check(str(values))

def run():
    page.goto(origin)
    page.wait_for_selector('#username')
    page.evaluate("""() => {
        const pair = new MessageChannel();
        window.testChannel = pair.port1;
        window.testChannel.onmessage = event => {
            window.result = event.data;
            document.body.dataset.received = ['token', 'server'].includes(event.data) ? event.data : 'file';
        };
        window.postMessage('snfin', location.origin, [pair.port2]);
    }""")
    page.locator('.server-action').click()
    page.locator('body[data-received=server]').wait_for()
    page.locator('.token-login').click()
    page.locator('body[data-received=token]').wait_for()
    page.locator('#username').fill('admin')
    page.locator('#password').fill('123456')
    page.locator('.login-button').click()
    page.locator('.summary-card').first.wait_for()
    assert page.locator('.main-nav button').count() == 7
    check('Login e visão mensal')
    month = page.locator('input[name=month]').input_value()
    page.get_by_label('Próximo mês').click()
    check('Avançar mês')
    assert page.locator('input[name=month]').input_value() != month
    page.get_by_label('Mês anterior').click()
    check('Voltar mês')
    tab(1)
    page.locator('.section-heading .primary-button').first.click()
    save(name='Conta de teste',initialBalance='1000')
    page.locator('.section-heading .primary-button').last.click()
    save(name='Mercado')
    tab(3)
    page.locator('.page-heading .primary-button').click()
    save(description='Cartão de teste',creditLimit='500')
    assert page.evaluate('snfinBack()')
    page.locator('.summary-card').first.wait_for()
    page.locator('.page-heading .primary-button').click()
    check('Novo lançamento')
    save(description='Teste SNFin',amount='25.75',categoryId='first-option')
    page.get_by_text('Teste SNFin',exact=True).first.wait_for()
    page.locator('[title=Comprovantes]').first.click()
    page.locator('[type=file]').set_input_files({'name':'teste.txt','mimeType':'text/plain','buffer':b'arquivo financeiro'})
    page.get_by_text('Enviar comprovante').click()
    page.locator('.modal-panel').wait_for(state='detached')
    page.locator('[title=Comprovantes]').first.click()
    page.locator('[title=Baixar]').first.click()
    page.locator('body[data-received=file]').wait_for()
    result = json.loads(page.evaluate('window.result'))
    assert result['name'] == 'teste.txt' and b64decode(result['body']) == b'arquivo financeiro'
    assert page.evaluate('snfinBack()')
    check('Comprovantes e Voltar')
    page.locator('[title="Marcar como pago"]').first.click()
    page.get_by_text('Hoje', exact=True).click()
    page.locator('[title="Lançamento pago"]').first.wait_for()
    tab(2)
    page.get_by_text('Teste SNFin',exact=True).first.wait_for()
    tab(4)
    page.locator('.filter-submit button').click()
    check('Gerar relatório')
    tab(5)
    page.locator('.heading-actions .primary-button').click()
    save(amount='300',categoryId='first-option')
    tab(6)
    page.locator('.history-card').first.wait_for()
    page.locator('.logout-button').click()
    page.locator('#username').wait_for()
    assert not errors, errors
    print('OK Histórico e saída')

with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=os.environ.get('CHROMIUM'),args=['--no-sandbox','--no-proxy-server'])
    page = browser.new_page(viewport={'width':360,'height':790}, is_mobile=True, has_touch=True, locale='pt-BR')
    page.set_default_timeout(4500)
    page.route('**/*',handle)
    page.on('pageerror',lambda error:errors.append(str(error)))
    page.on('response',lambda response:print(response.url,response.status) if response.status>=400 and response.status!=401 else None)
    page.on('console', lambda m: print(m.text[:240]) if m.type=='error' and '401' not in m.text else None)
    try:
        run()
    except Exception:
        print(errors,page.locator('body').inner_text()[-750:])
        raise
    finally:
        browser.close()
