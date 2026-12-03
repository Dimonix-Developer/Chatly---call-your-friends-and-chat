/* Chatly responsive navigation: TikTok-inspired desktop sidebar + mobile bottom bar. */
(() => {
  const desktop = window.matchMedia("(min-width: 900px)");
  const mobile = window.matchMedia("(max-width: 899px)");
  const desktopId = "chatlyDesktopSidebar";
  const mobileId = "chatly-mobile-nav";
  const destinations = [
    {label:"Главная",icon:"⌂",target:"appPanel",action:()=>window.scrollTo({top:0,behavior:"smooth"})},
    {label:"Поиск",icon:"⌕",target:"searchUsername",action:()=>scrollTarget("searchUsername",true)},
    {label:"Недавние",icon:"◷",target:"recentUsersList",action:()=>scrollTarget("recentUsersList")},
    {label:"Уведомления",icon:"♧",target:"notificationStatus",action:()=>scrollTarget("notificationStatus")},
    {label:"Профиль",icon:"☻",target:"accountOptionsPanel",action:()=>scrollTarget("accountOptionsPanel")}
  ];
  function scrollTarget(id,focus){
    const el=document.getElementById(id);if(!el)return;
    el.scrollIntoView({behavior:"smooth",block:"center"});
    if(focus&&el.focus)window.setTimeout(()=>el.focus(),350);
  }
  function addButton(parent,item,isMobile){
    const b=document.createElement("button");b.type="button";
    b.className=isMobile?"chatly-mobile-nav-button":"chatly-sidebar-link";
    b.dataset.target=item.target;
    b.innerHTML='<span class="chatly-sidebar-icon" aria-hidden="true">'+item.icon+'</span><span class="chatly-nav-label">'+item.label+'</span>';
    b.addEventListener("click",()=>{
      item.action();
      parent.querySelectorAll("button").forEach(x=>{x.classList.remove("is-active","active");x.setAttribute("aria-current","false");});
      b.classList.add(isMobile?"active":"is-active");b.setAttribute("aria-current","page");
    });
    parent.appendChild(b);
  }
  function isLoggedIn(){
    const app=document.getElementById("appPanel");
    return !!app && !app.classList.contains("hidden");
  }
  function sync(){
    const logged=isLoggedIn();
    document.body.classList.toggle("chatly-authenticated",logged);
    if(!logged){
      document.getElementById(desktopId)?.remove();
      document.getElementById(mobileId)?.remove();
    }
  }
  function render(){
    document.getElementById(desktopId)?.remove();
    document.getElementById(mobileId)?.remove();
    if(!isLoggedIn()){sync();return;}
    if(desktop.matches){
      const nav=document.createElement("nav");nav.id=desktopId;nav.setAttribute("aria-label","Основная навигация");
      const brand=document.createElement("div");brand.className="chatly-sidebar-brand";brand.textContent="Chatly";nav.appendChild(brand);
      const caption=document.createElement("div");caption.className="chatly-sidebar-caption";caption.textContent="Меню";nav.appendChild(caption);
      destinations.forEach((item,i)=>{addButton(nav,item,false);if(i===0)nav.lastElementChild.classList.add("is-active");});
      document.body.insertBefore(nav,document.querySelector("main"));
    } else {
      const nav=document.createElement("nav");nav.id=mobileId;nav.setAttribute("aria-label","Основная навигация");
      destinations.forEach((item,i)=>{addButton(nav,item,true);if(i===0)nav.lastElementChild.classList.add("active");});
      document.body.appendChild(nav);
    }
    sync();
  }
  if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",render,{once:true});else render();
  [desktop,mobile].forEach(q=>{if(q.addEventListener)q.addEventListener("change",render);else window.addEventListener("resize",render);});
  const app=document.getElementById("appPanel");
  if(app)new MutationObserver(render).observe(app,{attributes:true,attributeFilter:["class"]});
  window.addEventListener("pageshow",sync);
})();
