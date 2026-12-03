/* Classic Chatly: optional invitation to try the preserved major redesign. */
(() => {
  const dismissedKey = "chatly_big_update_invitation_dismissed";
  const upgradeUrl = "./new-version/";
  const style = document.createElement("style");
  style.textContent = `
    #chatlyBigUpdateBanner{display:flex;align-items:center;gap:14px;max-width:1120px;margin:14px auto 0;padding:14px 18px;border:1px solid rgba(117,136,255,.25);border-radius:18px;background:linear-gradient(110deg,rgba(32,35,55,.97),rgba(22,25,38,.97));color:#f5f4ff;box-shadow:0 10px 30px rgba(0,0,0,.15)}
    #chatlyBigUpdateBanner .chatly-update-copy{min-width:0;flex:1}
    #chatlyBigUpdateBanner strong{display:block;font-size:15px;line-height:1.35}
    #chatlyBigUpdateBanner span{display:block;margin-top:3px;color:#b8bad0;font-size:12px;line-height:1.45}
    #chatlyBigUpdateBanner button{width:auto;margin:0;padding:10px 15px;border-radius:12px;background:#7588ff;color:#fff;white-space:nowrap}
    #chatlyBigUpdateBanner .chatly-update-dismiss{width:34px;height:34px;padding:0;border-radius:50%;background:rgba(255,255,255,.08);font-size:22px;line-height:1}
    #chatlyBigUpdateModal{display:none;position:fixed;inset:0;z-index:50000;align-items:center;justify-content:center;padding:24px;background:#000;overflow:hidden}
    #chatlyBigUpdateModal.open{display:flex}
    #chatlyBigUpdateModal .chatly-update-close{position:absolute;top:24px;right:28px;width:48px;height:48px;margin:0;padding:0;border:1px solid #333;border-radius:50%;background:#101010;color:#fff;font-size:30px;line-height:1}
    #chatlyBigUpdateModal .chatly-update-content{width:100%;max-width:1400px;text-align:center;color:#fff}
    #chatlyBigUpdateModal h2{margin:0 0 12px;font-size:clamp(24px,4vw,48px);font-weight:650;letter-spacing:-.03em}
    #chatlyBigUpdateModal p{margin:0 auto 34px;max-width:620px;color:#b9b9c0;font-size:clamp(14px,1.5vw,18px);line-height:1.5}
    #chatlyBigUpdateTrack{position:relative;width:min(88vw,1220px);height:clamp(125px,29vw,420px);margin:0 auto;border:3px solid #38383b;border-radius:999px;background:#030303;box-shadow:inset 0 0 12px #000;overflow:hidden}
    #chatlyBigUpdateSlider{position:absolute;inset:0;width:100%;height:100%;margin:0;appearance:none;-webkit-appearance:none;background:transparent;outline:none;cursor:grab;z-index:2}
    #chatlyBigUpdateSlider:active{cursor:grabbing}
    #chatlyBigUpdateSlider::-webkit-slider-runnable-track{height:100%;background:transparent}
    #chatlyBigUpdateSlider::-moz-range-track{height:100%;background:transparent}
    #chatlyBigUpdateSlider::-webkit-slider-thumb{appearance:none;-webkit-appearance:none;width:clamp(84px,28vw,420px);height:calc(clamp(125px,29vw,420px) - 8px);max-width:34%;border:3px solid #37373a;border-radius:999px;background:#141414 url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='64' height='96' viewBox='0 0 64 96'%3E%3Cpath d='M14 12L49 48 14 84' fill='none' stroke='%23eeeeee' stroke-width='10' stroke-linecap='round' stroke-linejoin='round'/%3E%3C/svg%3E") center/26% 32% no-repeat;box-shadow:0 0 12px #000}
    #chatlyBigUpdateSlider::-moz-range-thumb{width:clamp(84px,28vw,420px);height:calc(clamp(125px,29vw,420px) - 8px);max-width:34%;border:3px solid #37373a;border-radius:999px;background:#141414}
    #chatlyBigUpdateStatus{min-height:24px;margin-top:22px;color:#c5c5ca;font-size:14px}
    @media(max-width:600px){#chatlyBigUpdateBanner{position:relative;display:grid;grid-template-columns:minmax(0,1fr);align-items:stretch;width:calc(100% - 24px);max-width:none;margin:12px 12px 0;padding:14px;gap:10px}#chatlyBigUpdateBanner .chatly-update-copy{width:100%;min-width:0;padding-right:34px;flex:none}#chatlyBigUpdateBanner strong{font-size:15px;overflow-wrap:anywhere}#chatlyBigUpdateBanner span{font-size:13px}#chatlyBigUpdateBanner .chatly-update-action{display:block;width:100%!important;min-height:46px;padding:12px 16px;flex:none;white-space:normal}#chatlyBigUpdateBanner .chatly-update-dismiss{position:absolute;top:10px;right:10px;width:34px!important;height:34px;flex:none}#chatlyBigUpdateModal{padding:14px}#chatlyBigUpdateModal .chatly-update-close{top:12px;right:12px;width:40px;height:40px}#chatlyBigUpdateModal .chatly-update-content{padding-top:48px}#chatlyBigUpdateModal h2{font-size:clamp(23px,7vw,34px);line-height:1.15}#chatlyBigUpdateModal p{font-size:14px;margin-bottom:24px}#chatlyBigUpdateTrack{width:100%;height:clamp(112px,35vw,170px);border-width:2px}#chatlyBigUpdateSlider::-webkit-slider-thumb{width:clamp(76px,25vw,120px);height:calc(clamp(112px,35vw,170px) - 8px)}#chatlyBigUpdateSlider::-moz-range-thumb{width:clamp(76px,25vw,120px);height:calc(clamp(112px,35vw,170px) - 8px)}#chatlyBigUpdateStatus{margin-top:16px;font-size:13px}}
    @media(prefers-reduced-motion:reduce){#chatlyBigUpdateModal *{scroll-behavior:auto!important}}
  `;
  document.head.appendChild(style);

  function install(){
    if(document.getElementById("chatlyBigUpdateBanner"))return;
    const header=document.querySelector("body > header");
    if(!header)return;
    const banner=document.createElement("section");
    banner.id="chatlyBigUpdateBanner";
    banner.setAttribute("aria-label","Предложение попробовать новое оформление Chatly");
    banner.innerHTML=`
      <div class="chatly-update-copy">
        <strong>Попробуйте большое обновление Chatly</strong>
        <span>Новый интерфейс уже готов — можно перейти и оценить его.</span>
      </div>
      <button type="button" class="chatly-update-action">Попробовать</button>
      <button type="button" class="chatly-update-dismiss" aria-label="Скрыть предложение">×</button>`;
    header.insertAdjacentElement("afterend",banner);

    const modal=document.createElement("div");
    modal.id="chatlyBigUpdateModal";
    modal.setAttribute("role","dialog");
    modal.setAttribute("aria-modal","true");
    modal.setAttribute("aria-labelledby","chatlyBigUpdateTitle");
    modal.innerHTML=`
      <button type="button" class="chatly-update-close" aria-label="Закрыть">×</button>
      <div class="chatly-update-content">
        <h2 id="chatlyBigUpdateTitle">Попробуйте большое обновление Chatly</h2>
        <p>Передвиньте ползунок вправо, чтобы открыть новую версию интерфейса. Старый Chatly останется доступен.</p>
        <div id="chatlyBigUpdateTrack">
          <input id="chatlyBigUpdateSlider" type="range" min="0" max="100" value="0" aria-label="Потяните ползунок вправо для перехода к новой версии">
        </div>
        <div id="chatlyBigUpdateStatus" aria-live="polite">Потяните стрелку до конца</div>
      </div>`;
    document.body.appendChild(modal);
    const slider=modal.querySelector("#chatlyBigUpdateSlider");
    const status=modal.querySelector("#chatlyBigUpdateStatus");
    const open=()=>{modal.classList.add("open");slider.value="0";status.textContent="Потяните стрелку до конца";};
    const close=()=>{modal.classList.remove("open");slider.value="0";};
    banner.querySelector(".chatly-update-action").addEventListener("click",open);
    banner.querySelector(".chatly-update-dismiss").addEventListener("click",()=>{banner.remove();localStorage.setItem(dismissedKey,"1");});
    modal.querySelector(".chatly-update-close").addEventListener("click",close);
    modal.addEventListener("click",e=>{if(e.target===modal)close();});
    window.addEventListener("keydown",e=>{if(e.key==="Escape"&&modal.classList.contains("open"))close();});
    slider.addEventListener("input",()=>{
      if(Number(slider.value)>=100){
        slider.disabled=true;status.textContent="Открываем большое обновление…";
        window.location.href=upgradeUrl;
      }
    });
  }
  function start(){
    if(localStorage.getItem(dismissedKey)==="1")return;
    install();
  }
  if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",start,{once:true});else start();
})();