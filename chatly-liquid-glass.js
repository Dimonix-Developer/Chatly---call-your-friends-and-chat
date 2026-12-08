/* Chatly optional Liquid Glass theme + installable desktop PWA helper. */
(() => {
  const THEME_KEY = "chatly_liquid_glass_enabled_v1";
  let installPrompt = null;
  const isDesktop = () => window.matchMedia("(min-width: 900px)").matches;
  const applyTheme = enabled => {
    document.body.classList.toggle("chatly-liquid-glass", enabled);
    try { localStorage.setItem(THEME_KEY, enabled ? "true" : "false"); } catch (_) {}
    const button = document.getElementById("chatlyLiquidGlassToggle");
    if (button) button.textContent = enabled ? "Выключить стекло" : "Включить стекло";
    const status = document.getElementById("chatlyLiquidGlassStatus");
    if (status) status.textContent = enabled ? "Liquid Glass включён" : "Обычный стиль включён";
  };
  function addControls() {
    const settings = document.getElementById("accountOptionsPanel");
    if (!settings) return;
    if (!document.getElementById("chatlyLiquidGlassControl")) {
      const row = document.createElement("div");
      row.id = "chatlyLiquidGlassControl";
      row.innerHTML = '<div><strong>Liquid Glass</strong><div id="chatlyLiquidGlassStatus" class="muted">Стеклянный интерфейс</div></div><button id="chatlyLiquidGlassToggle" type="button" class="secondary"></button>';
      settings.appendChild(row);
      row.querySelector("button").addEventListener("click", () => {
        applyTheme(!document.body.classList.contains("chatly-liquid-glass"));
      });
      applyTheme(document.body.classList.contains("chatly-liquid-glass") || localStorage.getItem(THEME_KEY) === "true");
    }
    if (isDesktop() && !document.getElementById("chatlyWindowsInstallControl")) {
      const wrap = document.createElement("div");
      wrap.id = "chatlyWindowsInstallControl";
      wrap.innerHTML = '<p class="muted">Установка Chatly как отдельного приложения Windows через Microsoft Edge или Chrome.</p><button id="chatlyWindowsInstallButton" type="button" class="secondary">Установить Chatly на Windows</button>';
      settings.appendChild(wrap);
      const button = wrap.querySelector("button");
      button.addEventListener("click", async () => {
        if (!installPrompt) {
          const status = wrap.querySelector("p");
          status.textContent = "Открой меню браузера → Приложения → Установить этот сайт как приложение.";
          return;
        }
        installPrompt.prompt();
        await installPrompt.userChoice;
        installPrompt = null;
        wrap.remove();
      });
      wrap.style.display = "block";
      if (!installPrompt) button.title = "Если автоматическая установка недоступна, появится инструкция";
    }
  }
  window.addEventListener("beforeinstallprompt", event => {
    event.preventDefault();
    installPrompt = event;
    const wrap = document.getElementById("chatlyWindowsInstallControl");
    if (wrap) wrap.style.display = "block";
  });
  window.addEventListener("appinstalled", () => {
    document.getElementById("chatlyWindowsInstallControl")?.remove();
  });
  function init() {
    try { applyTheme(localStorage.getItem(THEME_KEY) === "true"); } catch (_) { applyTheme(false); }
    addControls();
    const settings = document.getElementById("accountOptionsPanel");
    if (settings) new MutationObserver(addControls).observe(settings, { childList:true });
    const app = document.getElementById("appPanel");
    if (app) new MutationObserver(addControls).observe(app, { attributes:true, attributeFilter:["class"] });
    window.addEventListener("resize", addControls);
  }
  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init, { once:true });
  else init();
})();