(function () {
  function ready(fn) {
    if (document.readyState === "loading") {
      document.addEventListener("DOMContentLoaded", fn);
    } else {
      fn();
    }
  }

  function qs(name) {
    try {
      return new URLSearchParams(window.location.search).get(name);
    } catch (e) {
      return null;
    }
  }

  function ajaxUrl() {
    var cfg = window.FW_TRAMACO || {};
    return cfg.ajax || "/wp-admin/admin-ajax.php";
  }

  function openModal(guia, pdf) {
    if (!pdf) return;
    var existing = document.getElementById("fw-tramaco-modal");
    if (existing) {
      var frame = existing.querySelector("iframe");
      var title = existing.querySelector(".fw-tramaco-title");
      if (title) title.textContent = "Guia Tramaco " + (guia || "");
      if (frame) frame.src = pdf;
      var open = existing.querySelector(".fw-tramaco-open-tab");
      if (open) open.href = pdf;
      existing.style.display = "flex";
      document.body.style.overflow = "hidden";
      return;
    }
    var wrap = document.createElement("div");
    wrap.id = "fw-tramaco-modal";
    wrap.style.cssText =
      "display:flex;position:fixed;inset:0;z-index:2147483647;background:rgba(0,0,0,.72);align-items:center;justify-content:center;padding:16px;";
    wrap.innerHTML =
      '<div style="background:#fff;width:min(980px,96vw);height:min(92vh,920px);border-radius:10px;display:flex;flex-direction:column;overflow:hidden;box-shadow:0 12px 40px rgba(0,0,0,.35);">' +
      '<div style="display:flex;justify-content:space-between;align-items:center;gap:10px;padding:12px 16px;border-bottom:1px solid #eee;">' +
      '<strong class="fw-tramaco-title">Guia Tramaco ' + (guia || "") + "</strong>" +
      '<span><a class="button fw-tramaco-open-tab" href="' + pdf + '" target="_blank" rel="noopener">Abrir</a> ' +
      '<button type="button" class="button" id="fw-tramaco-print">Imprimir</button> ' +
      '<button type="button" class="button" id="fw-tramaco-close">Cerrar</button></span></div>' +
      '<iframe src="' + pdf + '" style="flex:1;width:100%;border:0;background:#f4f4f4;" title="Guia Tramaco"></iframe></div>';
    document.body.appendChild(wrap);
    document.body.style.overflow = "hidden";
    wrap.addEventListener("click", function (e) {
      if (e.target === wrap || e.target.id === "fw-tramaco-close") {
        wrap.style.display = "none";
        document.body.style.overflow = "";
      }
      if (e.target.id === "fw-tramaco-print") {
        var iframe = wrap.querySelector("iframe");
        try {
          iframe.contentWindow.focus();
          iframe.contentWindow.print();
        } catch (err) {
          window.open(pdf, "_blank");
        }
      }
    });
  }

  function orderIdFromPage() {
    var path = window.location.pathname || "";
    var m = path.match(/order-pay\/(\d+)/i) || path.match(/(?:order-received|pedido-recibido)\/(\d+)/i);
    if (m) return m[1];
    var nodes = document.querySelectorAll("li, p, strong");
    for (var i = 0; i < nodes.length; i++) {
      var txt = (nodes[i].textContent || "").replace(/\s+/g, " ").trim();
      var mm = txt.match(/N[uú]mero de pedido:\s*(\d+)/i);
      if (mm) return mm[1];
    }
    var end = path.match(/(\d{3,})\/?$/);
    return end && /(finalizar|checkout|compra|order-pay|recibid)/i.test(path) ? end[1] : (qs("order") || "");
  }

  function isAfterPay() {
    var path = window.location.pathname || "";
    var body = document.body ? document.body.className : "";
    return /order-pay|order-received|pedido-recibido|woocommerce-order-received/i.test(path + " " + body);
  }

  function showGuia(guia) {
    if (!guia) return;
    var el = document.getElementById("fw-tramaco-guia-num");
    if (el) {
      el.innerHTML = '<strong>Numero de guia:</strong> <a class="fw-tramaco-guia-link" href="https://www.tramaco.com.ec/rastreo.html" target="_blank" rel="noopener" style="color:#1d4ed8;text-decoration:underline;font-weight:600;">' + guia + "</a>";
      return;
    }
    var items = document.querySelectorAll("li, p");
    for (var i = 0; i < items.length; i++) {
      if (/N[uú]mero de pedido/i.test(items[i].textContent || "")) {
        var n = document.createElement(items[i].tagName);
        n.id = "fw-tramaco-guia-num";
        n.innerHTML = 'Numero de guia: <a class="fw-tramaco-guia-link" href="https://www.tramaco.com.ec/rastreo.html" target="_blank" rel="noopener" style="color:#1d4ed8;text-decoration:underline;font-weight:600;"><strong>' + guia + "</strong></a>";
        items[i].parentNode.insertBefore(n, items[i].nextSibling);
        return;
      }
    }
  }

  function loadCustomer(attempt) {
    var orderId = orderIdFromPage();
    var key = qs("key");
    if (!orderId) {
      if (attempt < 20) setTimeout(function () { loadCustomer(attempt + 1); }, 1000);
      return;
    }
    var body = new URLSearchParams();
    body.set("action", "fw_tramaco_modal");
    body.set("order_id", orderId);
    if (key) body.set("key", key);
    fetch(ajaxUrl(), {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8" },
      credentials: "same-origin",
      body: body.toString()
    })
      .then(function (r) { return r.json(); })
      .then(function (res) {
        if (res && res.success && res.data) {
          showGuia(res.data.guia);
          return;
        }
        if (attempt < 20) setTimeout(function () { loadCustomer(attempt + 1); }, 1500);
      })
      .catch(function () {
        if (attempt < 20) setTimeout(function () { loadCustomer(attempt + 1); }, 1500);
      });
  }

  function bindAdminButtons() {
    document.addEventListener("click", function (e) {
      var btn = e.target.closest && e.target.closest(".fw-tramaco-open-modal, .fw_imprimir_guia");
      if (!btn) return;
      e.preventDefault();
      var orderId = btn.getAttribute("data-order");
      var nonce = btn.getAttribute("data-nonce");
      var href = btn.getAttribute("href") || "";
      var key = btn.getAttribute("data-key") || "";
      var isCustomer = btn.getAttribute("data-customer") === "1" || (btn.className || "").indexOf("fw_imprimir_guia") !== -1;
      if (!orderId && href) {
        try {
          orderId = new URL(href, window.location.origin).searchParams.get("fw_guia") || "";
          if (!key) key = new URL(href, window.location.origin).searchParams.get("key") || "";
        } catch (err) {}
      }
      if (!orderId) {
        if (href && href !== "#") openModal("", href.split("?")[0]);
        return;
      }
      var body = new URLSearchParams();
      body.set("action", isCustomer ? "fw_tramaco_modal" : "fw_tramaco_admin_print");
      body.set("order_id", orderId);
      if (isCustomer) {
        if (key) body.set("key", key);
      } else {
        body.set("nonce", nonce || "");
      }
      fetch(ajaxUrl(), {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8" },
        credentials: "same-origin",
        body: body.toString()
      })
        .then(function (r) { return r.json(); })
        .then(function (res) {
          var pdf = res && res.success && res.data && res.data.pdf ? res.data.pdf : href;
          var guia = res && res.data ? res.data.guia : "";
          if (pdf && pdf !== "#") openModal(guia, pdf);
        })
        .catch(function () {
          if (href && href !== "#") openModal("", href);
        });
    });
  }

  function showError(text, title) {
    var existing = document.getElementById("fw-sap-error-modal");
    if (existing) existing.remove();
    var wrap = document.createElement("div");
    wrap.id = "fw-sap-error-modal";
    wrap.style.cssText =
      "display:flex;position:fixed;inset:0;z-index:2147483647;background:rgba(0,0,0,.55);align-items:center;justify-content:center;padding:16px;";
    wrap.innerHTML =
      '<div style="background:#fff;width:min(560px,94vw);border-radius:10px;padding:18px 20px;box-shadow:0 12px 40px rgba(0,0,0,.35);">' +
      '<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">' +
      "<strong></strong>" +
      '<button type="button" class="button" id="fw-sap-error-close">Cerrar</button></div>' +
      '<pre style="white-space:pre-wrap;word-break:break-word;background:#f8f8f8;border:1px solid #eee;padding:12px;max-height:50vh;overflow:auto;margin:0;font-size:13px;"></pre></div>';
    wrap.querySelector("strong").textContent = title || "Respuesta";
    wrap.querySelector("pre").textContent = text || "Sin detalle";
    document.body.appendChild(wrap);
    wrap.addEventListener("click", function (e) {
      if (e.target === wrap || e.target.id === "fw-sap-error-close") wrap.remove();
    });
  }

  function bindSapButtons() {
    document.addEventListener("click", function (e) {
      var errBtn = e.target.closest && e.target.closest(".fw-respuesta-icon, .fw-sap-error-icon");
      if (errBtn) {
        e.preventDefault();
        showError(errBtn.getAttribute("data-error") || "Sin detalle", errBtn.getAttribute("data-title") || "Respuesta");
        return;
      }
      var sendBtn = e.target.closest && e.target.closest(".fw-sap-reenviar, .fw-tramaco-reenviar");
      if (!sendBtn) return;
      e.preventDefault();
      if (sendBtn.disabled) return;
      sendBtn.disabled = true;
      var prev = sendBtn.textContent;
      sendBtn.textContent = "Enviando...";
      var isGuia = sendBtn.classList.contains("fw-tramaco-reenviar");
      var body = new URLSearchParams();
      body.set("action", isGuia ? "fw_tramaco_reenviar" : "fw_sap_reenviar");
      body.set("order_id", sendBtn.getAttribute("data-order") || "");
      body.set("nonce", sendBtn.getAttribute("data-nonce") || "");
      fetch(ajaxUrl(), {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8" },
        credentials: "same-origin",
        body: body.toString()
      })
        .then(function (r) { return r.json(); })
        .then(function (res) {
          if (res && res.success) {
            window.location.reload();
            return;
          }
          sendBtn.disabled = false;
          sendBtn.textContent = prev;
          showError((res && res.data && res.data.message) || "No se pudo reenviar", isGuia ? "Respuesta Guia" : "Respuesta SAP");
        })
        .catch(function () {
          sendBtn.disabled = false;
          sendBtn.textContent = prev;
          showError("No se pudo reenviar", isGuia ? "Respuesta Guia" : "Respuesta SAP");
        });
    });
  }

  ready(function () {
    bindAdminButtons();
    bindSapButtons();
  });
})();
