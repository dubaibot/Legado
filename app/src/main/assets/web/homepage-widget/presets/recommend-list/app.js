(function () {
  var esc = function (s) {
    return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c];
    });
  };
  var books = [];
  function applyTheme(t) {
    if (!t) return;
    var root = document.documentElement.style;
    root.setProperty("--hp-surface", t.surfaceVariant || "#eee");
    root.setProperty("--hp-text", t.onSurface || "#111");
    root.setProperty("--hp-muted", t.onSurfaceVariant || "#666");
    root.setProperty("--hp-primary", t.primary || "#6750a4");
  }
  function render(ctx) {
    applyTheme(ctx.theme || {});
    var rec = ctx.recommend || {};
    books = rec.books || [];
    var meta = ctx.widget || {};
    var title = document.getElementById("hp-title");
    if (title && meta.title) title.textContent = meta.title;
    var active = document.getElementById("hp-active");
    if (active) active.textContent = rec.active || "";
    var host = document.getElementById("hp-list");
    if (!host) return;
    if (!books.length) {
      host.innerHTML = '<div class="hp-empty">暂无推荐书籍</div>';
      return;
    }
    host.innerHTML = books.slice(0, 20).map(function (b, i) {
      var cover = b.coverUrl ? '<img class="hp-cover" src="' + esc(b.coverUrl) + '" alt="">' : '<div class="hp-cover"></div>';
      return '<button type="button" class="hp-item" data-index="' + i + '">' +
        '<span class="hp-rank">' + esc(b.rank || (i + 1)) + '</span>' + cover +
        '<span class="hp-info"><div class="hp-name">' + esc(b.name || b.title || "") + '</div>' +
        '<div class="hp-author">' + esc(b.author || b.subtitle || "") + '</div></span></button>';
    }).join("");
  }
  document.addEventListener("click", function (e) {
    var node = e.target && e.target.closest ? e.target.closest(".hp-item") : null;
    if (node) {
      var book = books[Number(node.getAttribute("data-index"))];
      if (book) __HP.openBook(book);
    }
  });
  applyTheme(__HP.getContext().theme);
  render(__HP.getContext());
  __HP.on("data", render);
  __HP.on("theme", applyTheme);
})();
