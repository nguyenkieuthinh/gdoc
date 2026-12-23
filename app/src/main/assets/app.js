'use strict';

var app = (function () {
  var TEXT = {
    vi: {
      view: 'View', open: 'Truy cập', empty: 'Chưa có link nào.\nDán link docx để bắt đầu.',
      pasteFirst: 'Hãy dán link trước', badLink: 'Link không hợp lệ', doc: 'Tài liệu',
      loading: 'Đang tìm file…', wait: 'Vui lòng đợi trong giây lát.', back: 'Quay lại',
      NOT_FOUND: ['?', 'Không tìm thấy file', 'Link hỏng, đã bị xóa hoặc chưa được chia sẻ.', 'Nhập link khác'],
      NOT_DOCX: ['!', 'Không phải file docx', 'App chỉ xem được file .docx. Link riêng tư cũng báo lỗi này.', 'Nhập link khác'],
      TOO_BIG: ['!', 'File quá lớn', 'App xem được file tối đa 25 MB.', 'Nhập link khác'],
      OFFLINE: ['×', 'Không có kết nối mạng', 'Kiểm tra mạng rồi thử lại.', 'Thử lại'],
      copied: '✓ Đã sao chép link', renamed: '✓ Đã đổi tên', deleteQ: 'Xóa mục này?', deleteSub: 'Mục sẽ bị xóa khỏi danh sách.',
      no: 'Hủy', settings: 'Cài đặt', dark: 'Chế độ tối', language: 'Ngôn ngữ', size: 'Kích thước chữ',
      clear: 'Xóa lịch sử', clearQ: 'Xóa lịch sử?', clearSub: 'Bạn có chắc muốn xóa toàn bộ lịch sử? Thao tác này không thể hoàn tác.',
      cancel: 'Hủy', confirm: 'Xác nhận', sizes: ['Nhỏ', 'Vừa', 'Lớn']
    },
    en: {
      view: 'View', open: 'Open', empty: 'No links yet.\nPaste a docx link to start.',
      pasteFirst: 'Paste a link first', badLink: 'Invalid link', doc: 'Document',
      loading: 'Looking for the file…', wait: 'Please wait a moment.', back: 'Back',
      NOT_FOUND: ['?', 'File not found', 'The link is broken, deleted or not shared.', 'Try another link'],
      NOT_DOCX: ['!', 'Not a docx file', 'Only .docx files can be viewed. Private links show this too.', 'Try another link'],
      TOO_BIG: ['!', 'File too large', 'Files up to 25 MB can be viewed.', 'Try another link'],
      OFFLINE: ['×', 'No connection', 'Check your network and try again.', 'Retry'],
      copied: '✓ Link copied', renamed: '✓ Renamed', deleteQ: 'Delete this item?', deleteSub: 'It will be removed from the list.',
      no: 'Cancel', settings: 'Settings', dark: 'Dark mode', language: 'Language', size: 'Text size',
      clear: 'Clear history', clearQ: 'Clear history?', clearSub: "Are you sure you want to clear all your history? This action can't be undone.",
      cancel: 'Cancel', confirm: 'Confirm', sizes: ['Small', 'Medium', 'Large']
    }
  };
  var FONT = [13, 16, 22];

  var ICON = {
    gear: 'M10.3 3h3.4l.5 2.6 1.6.9 2.5-.9 1.7 3-2 1.7v1.8l2 1.7-1.7 3-2.5-.9-1.6.9-.5 2.6h-3.4l-.5-2.6-1.6-.9-2.5.9-1.7-3 2-1.7v-1.8l-2-1.7 1.7-3 2.5.9 1.6-.9z M12 9a3 3 0 1 0 0 6 3 3 0 1 0 0-6z',
    docx: 'M5 2h9l5 5v15H5z M14 2v5h5 M8 11.5l1.8 7 2.2-5.5 2.2 5.5 1.8-7',
    pen: 'M4 20l4-1L19 8l-3-3L5 16z M14 7l3 3',
    copy: 'M9 9h11v11H9z M15 9V4H4v11h5',
    trash: 'M4 7h16 M9 7V4h6v3 M6 7l1 13h10l1-13 M10 11v5 M14 11v5',
    share: 'M12 15V3 M8 7l4-4 4 4 M7 11H5v10h14V11h-2',
    arrow: 'M19 12H5 M11 6l-6 6 6 6',
    moon: 'M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z',
    globe: 'M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18z M3 12h18 M12 3c-3 3-3 15 0 18 M12 3c3 3 3 15 0 18',
    size: 'M3 19L8 6l5 13 M4.8 15h6.4 M14 19l3.5-9 3.5 9 M15.3 16h4.4',
    chev: 'M9.5 4l5.5 8-5.5 8',
    tick: 'M4 12.5l5 5L20 6.5',
    cross: 'M6 6l12 12 M18 6L6 18'
  };
  function icon(name, size, width) {
    return '<svg aria-hidden="true" width="' + size + '" height="' + size + '" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="' +
      (width || 2) + '" stroke-linecap="round" stroke-linejoin="round"><path d="' + ICON[name] + '"></path></svg>';
  }
  function esc(s) {
    return String(s).replace(/[&<>"']/g, function (c) { return '&#' + c.charCodeAt(0) + ';'; });
  }

  // ---------- du lieu luu lai ----------
  var STORE = 'xemdocx';
  var data = { list: [], dark: false, size: 1, lang: (window.Native && String(Native.locale()).indexOf('vi') !== 0) ? 'en' : 'vi' };
  try {
    var saved = JSON.parse(localStorage.getItem(STORE) || '{}');
    if (Array.isArray(saved.list)) {
      data.list = saved.list.filter(function (x) { return x && typeof x.link === 'string' && typeof x.title === 'string'; });
    }
    if (typeof saved.dark === 'boolean') data.dark = saved.dark;
    if (saved.lang === 'vi' || saved.lang === 'en') data.lang = saved.lang;
    if (saved.size === 0 || saved.size === 1 || saved.size === 2) data.size = saved.size;
  } catch (e) { /* du lieu hong thi dung mac dinh */ }
  function save() {
    try { localStorage.setItem(STORE, JSON.stringify(data)); } catch (e) { /* bo qua */ }
  }
  function t() { return TEXT[data.lang]; }

  // ---------- trang thai man hinh ----------
  var view = { screen: 'home', input: '', error: '', code: '', link: '', title: '', html: '' };
  var sheet = null; // {type, index, tall}
  var seq = 0;
  var pending = 0;
  var zoom = 1;
  var badgeTimer = 0;
  var toastTimer = 0;
  var screenEl = document.getElementById('screen');
  var layer = document.getElementById('layer');
  var toastEl = document.getElementById('toast');

  function toast(message) {
    toastEl.textContent = message;
    toastEl.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { toastEl.hidden = true; }, 1600);
  }

  function theme() {
    document.documentElement.classList.toggle('dark', data.dark);
    document.documentElement.lang = data.lang;
    if (window.Native) Native.setBars(data.dark);
  }

  function go(screen) {
    view.screen = screen;
    sheet = null;
    render();
  }

  // ---------- ve man hinh ----------
  function home() {
    var items = data.list.map(function (x, i) {
      return '<div class="item"><button class="show" data-act="detail" data-i="' + i + '"><b class="ellipsis">' + esc(x.title) +
        '</b><small class="ellipsis">' + esc(x.link) + '</small></button><button class="iconbox" aria-label="docx" data-act="openItem" data-i="' + i + '">' +
        icon('docx', 28, 1.6) + '</button></div>';
    }).join('');
    return '<div class="page"><button class="gear" aria-label="' + t().settings + '" data-act="settings">' + icon('gear', 22) + '</button>' +
      '<form class="search" novalidate><input id="link" type="url" inputmode="url" autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="Links" aria-label="Links" value="' +
      esc(view.input) + '"' + (view.error ? ' class="bad"' : '') + '><button class="btn primary" type="submit">' + t().view + '</button></form>' +
      (view.error ? '<p class="error">⚠ ' + t()[view.error] + '</p>' : '') +
      '<div class="bar"></div>' +
      (items ? '<div class="items">' + items + '</div>' : '<p class="empty">' + t().empty + '</p>') + '</div>';
  }

  function status() {
    var middle, bottom = '<button class="btn" data-act="home">' + t().back + '</button>';
    if (view.code === 'LOADING') {
      middle = '<div class="spinner"></div><h1>' + t().loading + '</h1><p>' + t().wait + '</p>';
    } else {
      var e = t()[view.code] || t().NOT_FOUND;
      middle = '<div class="mark">' + e[0] + '</div><h1>' + e[1] + '</h1><p>' + e[2] + '</p><button class="btn primary" data-act="' +
        (view.code === 'OFFLINE' ? 'retry' : 'other') + '">' + e[3] + '</button>';
    }
    return '<div class="page"><div class="status"><div class="middle">' + middle + '</div>' + bottom + '</div></div>';
  }

  function row(act, name, label, value) {
    return '<button class="row" data-act="' + act + '"><span class="lead">' + icon(name, 28, 1.5) + '</span><span class="grow">' + label +
      '</span><span class="value">' + (value ? '<span>' + value + '</span>' : '') + icon('chev', 26, 1.5) + '</span></button>';
  }

  function settings() {
    var line = '<div class="divider"></div>';
    var names = { vi: 'Tiếng Việt', en: 'English' };
    return '<div class="page"><div class="head"><button class="iconbtn" aria-label="' + t().back + '" data-act="home">' + icon('arrow', 28, 1.6) +
      '</button><h1>' + t().settings + '</h1></div><div class="rows">' +
      '<button class="row" role="switch" aria-checked="' + data.dark + '" data-act="dark"><span class="lead">' + icon('moon', 28, 1.5) +
      '</span><span class="grow">' + t().dark + '</span><span class="switch' + (data.dark ? ' on' : '') + '"><i>' +
      icon(data.dark ? 'tick' : 'cross', 16, 2.5) + '</i></span></button>' + line +
      row('lang', 'globe', t().language, names[data.lang]) + line +
      row('size', 'size', t().size, t().sizes[data.size]) + line +
      row('clear', 'trash', t().clear, '') + '</div></div>';
  }

  function reader() {
    return '<div class="reader"><h1 class="ellipsis">' + esc(view.title) + '</h1><div class="frame" id="frame"><div class="doc" id="doc"></div></div>' +
      '<div class="badge" id="badge" hidden></div></div>';
  }

  function render() {
    var old = document.getElementById('frame');
    var keep = old ? { top: old.scrollTop, left: old.scrollLeft } : null;
    screenEl.innerHTML = view.screen === 'settings' ? settings() : view.screen === 'status' ? status() :
      view.screen === 'reader' ? reader() : home();
    if (view.screen === 'reader') {
      document.getElementById('doc').innerHTML = view.html; // html da duoc Java escape
      applyZoom(zoom, false);
      var frame = document.getElementById('frame');
      if (keep) { frame.scrollTop = keep.top; frame.scrollLeft = keep.left; }
      gestures(frame);
    }
    renderSheet(false);
  }

  // ---------- bang truot ----------
  function option(act, value, on, label, sub, px) {
    return '<button class="option' + (on ? ' on' : '') + '" aria-pressed="' + on + '" data-act="' + act + '" data-v="' + value + '">' +
      (px ? '<span class="preview" style="font-size:' + px + 'px">Aa</span>' : '') +
      '<span class="grow"><b>' + label + '</b>' + (sub ? '<small>' + sub + '</small>' : '') + '</span>' +
      '<span class="radio">' + (on ? icon('tick', 18, 3) : '') + '</span></button>';
  }

  function sheetBody() {
    var item = data.list[sheet.index];
    switch (sheet.type) {
      case 'detail':
        return '<div class="titlebar"><h2 class="ellipsis">' + esc(item.title) + '</h2><button class="iconbtn" aria-label="Edit name" data-act="rename">' +
          icon('pen', 26) + '</button><span class="grow"></span><button class="iconbox big" aria-label="docx" data-act="openItem" data-i="' + sheet.index + '">' +
          icon('docx', 32, 1.6) + '</button></div>' +
          '<div class="linkbox"><div class="grow"><div class="linkline"><b>Tt</b><span class="grow ellipsis">' + esc(item.link) +
          '</span></div><span class="chip">docx</span></div><button class="iconbtn" aria-label="Copy" data-act="copy">' + icon('copy', 22) + '</button></div>' +
          '<div class="bottom"><div class="pair"><button class="btn" data-act="askDelete">' + icon('trash', 20) + 'Delete</button>' +
          '<button class="btn" data-act="share">' + icon('share', 20) + 'Share</button></div>' +
          '<button class="btn primary" data-act="openItem" data-i="' + sheet.index + '">' + t().open + '</button></div>';
      case 'rename':
        return '<label class="field">Edit name:<input id="name" type="text" maxlength="120" placeholder="Enter a custom name"></label>' +
          '<div class="pair"><button class="btn small" data-act="toDetail">Cancel</button><button class="btn small primary" data-act="saveName">Confirm</button></div>';
      case 'delete':
        return '<h2 class="center">' + t().deleteQ + '</h2><p class="center">' + t().deleteSub + '</p><div class="pair"><button class="btn small" data-act="toDetail">' +
          t().no + '</button><button class="btn small primary" data-act="doDelete">Delete</button></div>';
      case 'lang':
        return '<h2>Language · Ngôn ngữ</h2>' + option('setLang', 'en', data.lang === 'en', 'English', 'Tiếng Anh') +
          option('setLang', 'vi', data.lang === 'vi', 'Tiếng Việt', 'Vietnamese');
      case 'size':
        return '<h2>' + t().size + '</h2>' + t().sizes.map(function (label, i) {
          return option('setSize', i, data.size === i, label, '', [14, 20, 28][i]);
        }).join('');
      case 'clear':
        return '<h2>' + t().clearQ + '</h2><p>' + t().clearSub + '</p><div class="pair"><button class="btn small" data-act="close">' + t().cancel +
          '</button><button class="btn small primary" data-act="doClear">' + t().confirm + '</button></div>';
    }
    return '';
  }

  function renderSheet(enter) {
    if (!sheet) { layer.innerHTML = ''; return; }
    var cls = 'sheet' + (sheet.type === 'detail' ? ' detail' : '') + (sheet.tall ? ' tall' : '') + (enter ? ' enter' : '');
    layer.innerHTML = '<button class="shade" aria-label="close" data-act="close"></button><div class="' + cls +
      '" role="dialog"><button class="grip" aria-label="drag"><span></span></button>' + sheetBody() + '</div>';
    grip(layer.querySelector('.grip'));
  }

  function openSheet(type, index) {
    sheet = { type: type, index: index, tall: false };
    renderSheet(true);
  }

  function closeSheet() {
    if (sheet && (sheet.type === 'rename' || sheet.type === 'delete')) openSheet('detail', sheet.index);
    else { sheet = null; renderSheet(false); }
  }

  // vuot len de mo cao, vuot xuong de thu lai hoac dong
  function grip(el) {
    var startY = null;
    el.addEventListener('pointerdown', function (e) { startY = e.clientY; el.setPointerCapture(e.pointerId); });
    el.addEventListener('pointerup', function (e) {
      if (startY === null || !sheet) return;
      var dy = e.clientY - startY;
      startY = null;
      var box = el.parentElement;
      if (dy < -20) { sheet.tall = true; box.classList.add('tall'); }
      else if (dy > 20) {
        if (sheet.tall) { sheet.tall = false; box.classList.remove('tall'); }
        else closeSheet();
      }
    });
  }

  // ---------- mo file ----------
  function normalize(value) {
    var v = value.trim();
    if (!/^[a-z][a-z0-9+.-]*:\/\//i.test(v)) {
      if (!/^[^\s/]+\.[a-z]{2,}(\/|$)/i.test(v)) return '';
      v = 'https://' + v;
    }
    try {
      var u = new URL(v);
      if ((u.protocol !== 'http:' && u.protocol !== 'https:') || u.hostname.indexOf('.') < 0 || /\s/.test(v)) return '';
    } catch (e) { return ''; }
    return v;
  }

  function titleOf(link) {
    var name = '';
    try {
      name = decodeURIComponent(new URL(link).pathname.split('/').filter(Boolean).pop() || '');
    } catch (e) { /* giu ten mac dinh */ }
    name = name.replace(/\.docx$/i, '');
    return !name || /^(edit|view|export|uc|open|preview)$/i.test(name) ? t().doc : name;
  }

  function openLink(link) {
    pending = ++seq;
    view.link = link;
    view.code = 'LOADING';
    go('status');
    Native.open(String(pending), link);
  }

  function onResult(id, code) {
    if (Number(id) !== pending || view.screen !== 'status') return;
    pending = 0;
    if (code !== 'OK') {
      view.code = code;
      render();
      return;
    }
    view.html = Native.takeHtml(String(id));
    var at = data.list.findIndex(function (x) { return x.link === view.link; });
    var item = at >= 0 ? data.list.splice(at, 1)[0] : { link: view.link, title: titleOf(view.link) };
    data.list.unshift(item);
    data.list.length = Math.min(data.list.length, 100);
    save();
    view.title = item.title;
    view.input = '';
    zoom = 1;
    go('reader');
  }

  function goHome() {
    if (pending) { pending = 0; Native.cancel(); }
    view.html = '';
    view.error = '';
    go('home');
  }

  // ---------- phong to, thu nho, vuot de quay lai ----------
  function applyZoom(z, show) {
    zoom = Math.min(3, Math.max(0.5, z));
    var doc = document.getElementById('doc');
    if (!doc) return;
    doc.style.fontSize = (FONT[data.size] * zoom) + 'px';
    doc.style.width = (Math.max(1, zoom) * 100) + '%';
    if (!show) return;
    var badge = document.getElementById('badge');
    badge.textContent = Math.round(zoom * 100) + '%';
    badge.hidden = false;
    clearTimeout(badgeTimer);
    badgeTimer = setTimeout(function () { badge.hidden = true; }, 1200);
  }

  function gestures(frame) {
    var startY = null, startDist = 0, startZoom = 1, queued = 0;
    function distance(e) {
      return Math.hypot(e.touches[0].clientX - e.touches[1].clientX, e.touches[0].clientY - e.touches[1].clientY);
    }
    frame.addEventListener('touchstart', function (e) {
      if (e.touches.length === 2) { startDist = distance(e); startZoom = zoom; startY = null; }
      else startY = frame.scrollTop <= 0 && frame.scrollLeft <= 0 ? e.touches[0].clientY : null;
    }, { passive: true });
    frame.addEventListener('touchmove', function (e) {
      if (e.touches.length !== 2 || !startDist) return;
      e.preventDefault();
      var next = startZoom * distance(e) / startDist;
      // moi khung hinh chi dan trang lai mot lan
      if (!queued) requestAnimationFrame(function () { applyZoom(queued, true); queued = 0; });
      queued = next;
    }, { passive: false });
    frame.addEventListener('touchend', function (e) {
      if (e.touches.length < 2) startDist = 0;
      if (startY !== null && e.touches.length === 0 && e.changedTouches[0].clientY - startY > 90) goHome();
      startY = null;
    });
    frame.addEventListener('dblclick', function () {
      window.getSelection().removeAllRanges(); // cham hai lan la phong to, khong boi den chu
      applyZoom(zoom === 1 ? 2 : 1, true);
    });
  }

  // ---------- su kien ----------
  var ACTIONS = {
    home: goHome,
    settings: function () { go('settings'); },
    detail: function (el) { openSheet('detail', Number(el.dataset.i)); },
    openItem: function (el) { openLink(data.list[Number(el.dataset.i)].link); },
    retry: function () { openLink(view.link); },
    other: function () { view.input = ''; goHome(); },
    close: closeSheet,
    toDetail: closeSheet,
    rename: function () { openSheet('rename', sheet.index); },
    saveName: function () {
      var name = document.getElementById('name').value.trim();
      if (name) { data.list[sheet.index].title = name; save(); render(); toast(t().renamed); }
      openSheet('detail', sheet.index);
    },
    askDelete: function () { openSheet('delete', sheet.index); },
    doDelete: function () {
      var gone = data.list.splice(sheet.index, 1)[0];
      Native.forget(gone.link);
      save();
      sheet = null;
      render();
    },
    copy: function () { Native.copy(data.list[sheet.index].link); toast(t().copied); },
    share: function () { var x = data.list[sheet.index]; Native.share(x.title, x.link); },
    dark: function () { data.dark = !data.dark; save(); theme(); render(); },
    lang: function () { openSheet('lang'); },
    size: function () { openSheet('size'); },
    clear: function () { openSheet('clear'); },
    setLang: function (el) { data.lang = el.dataset.v; save(); theme(); sheet = null; render(); },
    setSize: function (el) { data.size = Number(el.dataset.v); save(); sheet = null; render(); },
    doClear: function () { data.list = []; Native.forgetAll(); save(); goHome(); }
  };

  document.addEventListener('click', function (e) {
    var el = e.target.closest('[data-act]');
    if (el) ACTIONS[el.dataset.act](el);
  });
  document.addEventListener('submit', function (e) {
    e.preventDefault();
    var input = document.getElementById('link');
    view.input = input.value;
    if (!input.value.trim()) { view.error = 'pasteFirst'; render(); return; }
    var link = normalize(input.value);
    if (!link) { view.error = 'badLink'; render(); return; }
    view.error = '';
    input.blur();
    openLink(link);
  });
  document.addEventListener('input', function (e) {
    if (e.target.id === 'link') view.input = e.target.value;
  });

  theme();
  render();

  return {
    onResult: onResult,
    // nut Back cua Android; tra ve false thi thoat app
    back: function () {
      if (sheet) { closeSheet(); return true; }
      if (view.screen !== 'home') { goHome(); return true; }
      return false;
    }
  };
})();
