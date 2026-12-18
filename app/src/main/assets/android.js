(() => {
  'use strict';
  let channel;
  function offerConnectionActions() {
    const card = document.querySelector('.login-card');
    if (!channel) return;
    const add = (parent, className, label, message) => {
      if (!parent || parent.querySelector('.' + className)) return;
      const action = document.createElement('button');
      action.className = 'text-button ' + className;
      action.type = 'button';
      action.textContent = label;
      action.addEventListener('click', () => channel.postMessage(message));
      parent.append(action);
    };
    add(card, 'token-login', 'Acessar com token', 'token');
    add(card || document.querySelector('.session-actions'), 'server-action', 'Servidor', 'server');
  }
  window.addEventListener('message', event => {
    if ((event.origin && event.origin !== 'null' && event.origin !== location.origin) ||
        event.data !== 'snfin' || !event.ports[0]) return;
    channel = event.ports[0];
    offerConnectionActions();
  });

  // O Angular baixa o Blob com a sessão e o espaço corretos. O Android só escolhe o destino.
  const click = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = async function () {
    if (!this.download || this.protocol !== 'blob:') return click.call(this);
    try {
      const blob = await (await fetch(this.href)).blob();
      if (!channel || blob.size > 5 * 1024 * 1024) throw new Error();
      const reader = new FileReader();
      reader.onload = () => channel.postMessage(JSON.stringify({
        name: this.download.slice(0, 150), mime: blob.type, body: reader.result.split(',')[1]
      }));
      reader.onerror = () => alert('Não foi possível ler o comprovante.');
      reader.readAsDataURL(blob);
    } catch {
      alert('Não foi possível baixar o comprovante. Tente novamente.');
    }
  };

  let active;
  const sync = () => {
    offerConnectionActions();
    const tab = document.querySelector('.main-nav button.active');
    if (tab !== active) {
      active = tab;
      if (tab) {
        tab.scrollIntoView({block: 'nearest', inline: 'center'});
        window.scrollTo(0, 0);
      }
    }
  };
  new MutationObserver(sync).observe(document.querySelector('snfin-root'),
    {childList:true, subtree:true, attributes:true, attributeFilter:['aria-current']});
  sync();

  window.snfinBack = () => {
    const close = document.querySelector('.close-modal');
    if (close) { close.click(); return true; }
    const home = document.querySelector('.main-nav button');
    if (home && !home.classList.contains('active')) { home.click(); return true; }
    return false;
  };
})();
