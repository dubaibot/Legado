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
    root.setProperty("--hp-bg", t.background || "#fff");
    root.setProperty("--hp-surface", t.surfaceVariant || "#eee");
    root.setProperty("--hp-text", t.onSurface || "#111");
    root.setProperty("--hp-muted", t.onSurfaceVariant || "#666");
    root.setProperty("--hp-primary", t.primary || "#6750a4");
  }
  function render(ctx) {
    applyTheme(ctx.theme || {});
    var meta = ctx.widget || {};
    var cols = Math.max(1, Math.min(6, Number(meta.columns) || 3));
    document.documentElement.style.setProperty("--hp-cols", String(cols));
    var title = document.getElementById("hp-title");
    if (title) title.textContent = (meta.title && meta.title !== "我的书架") ? meta.title : "阅读记录";
    books = (ctx.shelf && ctx.shelf.length ? ctx.shelf : (ctx.recentBooks || []));
    var host = document.getElementById("hp-books");
    if (!host) return;
    if (!books.length) {
      host.innerHTML = '<div class="hp-empty">暂无书籍</div>';
      return;
    }
    host.innerHTML = books.slice(0, 12).map(function (b, i) {
      var cover = b.coverUrl ? '<img class="hp-cover" src="' + esc(b.coverUrl) + '" alt="">' : '<div class="hp-cover"></div>';
      return '<button type="button" class="hp-book" data-index="' + i + '">' + cover + '<div class="hp-name">' + esc(b.name || "未命名") + '</div></button>';
    }).join("");
  }
  document.addEventListener("click", function (e) {
    var node = e.target && e.target.closest ? e.target.closest(".hp-book") : null;
    if (node) {
      var book = books[Number(node.getAttribute("data-index"))];
      if (book) __HP.openBook(book);
    }
  });
  var titleBtn = document.getElementById("hp-title");
  if (titleBtn) titleBtn.addEventListener("click", function () { __HP.openHistory(); });
  var shelfBtn = document.getElementById("hp-shelf-btn");
  if (shelfBtn) shelfBtn.addEventListener("click", function () { __HP.openShelf(); });
  applyTheme(__HP.getContext().theme);
  render(__HP.getContext());
  __HP.on("data", render);
  __HP.on("theme", applyTheme);
})();
