/* Chatly responsive navigation with an on/off setting. */
(() => {
  const desktop=window.matchMedia("(min-width: 900px)");
  const desktopId="chatlyDesktopSidebar",mobileId="chatly-mobile-nav";
  const settingKey="chatly_new_interface_enabled_v2";
  const destinations=[
    {label:"Главная",icon:"⌂",target:"appPanel",action:()=>window.scrollTo({top:0,behavior:"smooth"})},
    {label:"Поиск",icon:"⌕",target:"searchUsername",action:()=>scrollTarget("searchUsername",true)},
    {label:"Недавние",icon:"◷",target:"recentUsersList",action:()=>scrollTarget("recentUsersList")},
    {label:"Уведомления",icon:"♧",target:"notificationStatus",action:()=>scrollTarget("notificationStatus")},
    {label:"Профиль",icon:"☻",target:"accountOptionsPanel",action:()=>scrollTarget("accountOptionsPanel")}
  ];
  function enabled(){return localStorage.getItem(settingKey)!=="false";}
  function loggedIn(){const app=document.getElementById("appPanel");return !!app&&!app.classList.contains("hidden");}
  function scrollTarget(id,focus){const el=document.getElementById(id);if(!el)return;el.scrollIntoView({behavior:"smooth",block:"center"});if(focus&&el.focus)setTimeout(()=>el.focus(),350);}
  function addButton(parent,item,mobile){
    const b=document.createElement("button");b.type="button";b.className=mobile?"chatly-mobile-nav-button":"chatly-sidebar-link";b.dataset.target=item.target;
    b.innerHTML='<span class="chatly-sidebar-icon" aria-hidden="true">'+item.icon+'</span><span class="chatly-nav-label">'+item.label+'</span>';
    b.addEventListener("click",()=>{item.action();parent.querySelectorAll("button").forEach(x=>{x.classList.remove("is-active","active");x.setAttribute("aria-current","false");});b.classList.add(mobile?"active":"is-active");b.setAttribute("aria-current","page");});
    parent.appendChild(b);
  }
  function syncSettingControl(){
    const toggle=document.getElementById("chatlyNewInterfaceToggle");
    if(toggle){toggle.checked=enabled();toggle.onchange=()=>{localStorage.setItem(settingKey,toggle.checked?"true":"false");if(!toggle.checked){localStorage.setItem("chatly_keep_new_interface_v1","no");location.replace("https://dimonix-developer.github.io/Chatly---call-your-friends-and-chat/");return;}render();};}
  }
  function render(){
    document.getElementById(desktopId)?.remove();document.getElementById(mobileId)?.remove();
    const active=loggedIn()&&enabled();
    document.body.classList.toggle("chatly-new-interface",active);
    document.body.classList.toggle("chatly-authenticated",loggedIn());
    if(active){
      if(desktop.matches){
        const nav=document.createElement("nav");nav.id=desktopId;nav.setAttribute("aria-label","Основная навигация");
        const brand=document.createElement("div");brand.className="chatly-sidebar-brand";brand.textContent="Chatly 2027";nav.appendChild(brand);
        const caption=document.createElement("div");caption.className="chatly-sidebar-caption";caption.textContent="Меню";nav.appendChild(caption);
        destinations.forEach((item,i)=>{addButton(nav,item,false);if(i===0)nav.lastElementChild.classList.add("is-active");});
        const ai=document.createElement("button");ai.type="button";ai.className="chatly-sidebar-link chatly-ai-sidebar-link";ai.innerHTML='<span class="chatly-sidebar-icon" aria-hidden="true">✦</span><span class="chatly-nav-label">Chatly AI <span class="chatly-ai-beta">BETA</span></span>';ai.addEventListener("click",()=>{location.href="./ai.html";});nav.appendChild(ai);
        document.body.insertBefore(nav,document.querySelector("main"));
      }else{
        const nav=document.createElement("nav");nav.id=mobileId;nav.setAttribute("aria-label","Основная навигация");
        destinations.forEach((item,i)=>{addButton(nav,item,true);if(i===0)nav.lastElementChild.classList.add("active");});
        document.body.appendChild(nav);
      }
    }
    syncSettingControl();
  }
  if(document.readyState==="loading")document.addEventListener("DOMContentLoaded",render,{once:true});else render();
  if(desktop.addEventListener)desktop.addEventListener("change",render);else window.addEventListener("resize",render);
  const app=document.getElementById("appPanel");if(app)new MutationObserver(render).observe(app,{attributes:true,attributeFilter:["class"]});
  window.addEventListener("pageshow",render);
})();