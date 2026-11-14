// 文档正文和目录由 Markdown 生成；这里仅负责导航交互与位置高亮。
(() => {
  const toggle = document.querySelector('.nav-toggle');
  const nav = document.querySelector('.topnav');
  const header = document.querySelector('.topbar');
  function updateHeader() {
    if (header) document.documentElement.style.setProperty('--doc-header-offset', `${header.getBoundingClientRect().height + 16}px`);
  }
  toggle?.addEventListener('click', () => {
    const expanded = nav.classList.toggle('open');
    toggle.setAttribute('aria-expanded', String(expanded));
    updateHeader();
  });
  updateHeader();
  if (globalThis.ResizeObserver && header) new ResizeObserver(updateHeader).observe(header);
  const links = [...document.querySelectorAll('#toc-desktop a, #toc-mobile a')];
  if (globalThis.IntersectionObserver) {
    const observer = new IntersectionObserver(entries => {
      const visible = entries.filter(e => e.isIntersecting);
      if (!visible.length) return;
      const id = visible[0].target.id;
      links.forEach(a => a.classList.toggle('active', decodeURIComponent(a.hash.slice(1)) === id));
    }, {rootMargin: '-15% 0px -65% 0px'});
    document.querySelectorAll('main h2, main h3').forEach(h => observer.observe(h));
  }
})();
