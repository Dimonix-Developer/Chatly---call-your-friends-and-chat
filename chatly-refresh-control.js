/* Chatly manual refresh slider — Дополнительно */
(() => {
  function install(){
    if(document.getElementById("chatlyRefreshButton"))return;
    const settings=document.getElementById("accountOptionsPanel");
    if(!settings)return;
    const button=document.createElement("button");
    button.id="chatlyRefreshButton";button.type="button";button.className="secondary";
    button.textContent="↻ Обновить Chatly";button.setAttribute("aria-haspopup","dialog");
    button.style.cssText="width:100%;margin-top:18px";
    const hint=document.createElement("p");
    hint.className="muted";hint.textContent="Ручная проверка обновлений. Перемести ползунок до конца, чтобы проверить новую версию и перезапустить Chatly.";
    const modal=document.createElement("div");
    modal.id="chatlyRefreshModal";modal.setAttribute("role","dialog");modal.setAttribute("aria-modal","true");
    modal.setAttribute("aria-labelledby","chatlyRefreshTitle");
    modal.innerHTML=`
      <section class="chatly-refresh-card">
        <button type="button" class="chatly-refresh-close" aria-label="Закрыть">×</button>
        <div class="chatly-refresh-symbol">↻</div>
        <h2 id="chatlyRefreshTitle">Обновить Chatly</h2>
        <p>Передвинь ползунок вправо, чтобы проверить обновления и перезагрузить сайт.</p>
        <div class="chatly-refresh-track">
          <input id="chatlyRefreshSlider" type="range" min="0" max="100" value="0" aria-label="Передвинь вправо для обновления">
          <span class="chatly-refresh-arrow">→</span>
        </div>
        <div id="chatlyRefreshStatus" aria-live="polite">Потяни ползунок до конца</div>
      </section>`;
    document.body.appendChild(modal);
    settings.append(button,hint);
    const slider=modal.querySelector("#chatlyRefreshSlider");
    const status=modal.querySelector("#chatlyRefreshStatus");
    const close=()=>{modal.classList.remove("open");slider.disabled=false;slider.value=0;slider.style.setProperty("--progress","0%");status.textContent="Потяни ползунок до конца";};
    button.addEventListener("click",()=>modal.classList.add("open"));
    modal.querySelector(".chatly-refresh-close").addEventListener("click",close);
    modal.addEventListener("click",e=>{if(e.target===modal)close();});
    slider.addEventListener("input",()=>{
      slider.style.setProperty("--progress",slider.value+"%");
      if(Number(slider.value)>=100){
        slider.disabled=true;button.disabled=true;status.textContent="Проверяем обновления…";
        const finish=async()=>{
          try{const registration=await navigator.serviceWorker?.getRegistration();if(registration)await registration.update();}
          catch(error){console.warn("Chatly update check:",error);}
          status.textContent="Готово! Перезапускаем Chatly…";
          const url=new URL(window.location.href);url.searchParams.set("_chatlyRefresh",Date.now().toString());
          window.location.replace(url.toString());
        };
        finish();
      }
    });
  }
  if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",install,{once:true});else install();
})();