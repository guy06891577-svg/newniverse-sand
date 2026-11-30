(()=>{const t=setInterval(()=>{if(window.NVNative&&!NVNative.__ctl){NVNative.__ctl=1;
 const S=window.__cs=Object.assign({bright:.5,auto:false,ring:2,dnd:false,dndAccess:false,torch:false,writeSettings:true,rot:true,vol:.4},JSON.parse(sessionStorage.getItem('CTLS')||'{}'));
 window.__ctlCalls=[];window.__panel=null;
 NVNative.ctl=(cmd,a)=>{__ctlCalls.push(cmd+':'+a);const o={r:'ok'};
  if(cmd==='get')return JSON.stringify(Object.assign({},S));
  const tog=(k)=>{const p=S[k];S[k]=a==='t'?!p:a==='1';o.v=S[k];o.prev=p};
  if(cmd==='bright'){if(!S.writeSettings)return JSON.stringify({r:'needWrite'});o.prev=S.bright;S.bright=Math.max(.03,Math.min(1,+a));o.v=S.bright;if(S.auto)S.auto=false}
  else if(cmd==='auto'){if(!S.writeSettings)return JSON.stringify({r:'needWrite'});tog('auto')}
  else if(cmd==='rot'){if(!S.writeSettings)return JSON.stringify({r:'needWrite'});tog('rot')}
  else if(cmd==='dnd'){if(!S.dndAccess)return JSON.stringify({r:'needDnd'});tog('dnd')}
  else if(cmd==='torch'){tog('torch')}
  else if(cmd==='ring'){const m={normal:2,vibrate:1,silent:0,int0:0,int1:1,int2:2}[a];if(m===0&&!S.dndAccess)return JSON.stringify({r:'needDnd'});o.prev=S.ring;S.ring=m;o.v=m}
  else if(cmd==='vol'){o.prev=S.vol;S.vol=a==='+'?Math.min(1,S.vol+.15):a==='-'?Math.max(0,S.vol-.15):Math.max(0,Math.min(1,+a));o.v=S.vol}
  else if(cmd==='panel'){window.__panel=a;o.r=['bt','loc','hot'].includes(a)?'settings':'panel'}
  return JSON.stringify(o)};
 clearInterval(t)}},5);setTimeout(()=>clearInterval(t),5000)})();
