(()=>{const t=setInterval(()=>{if(window.NVNative&&!NVNative.__sp){NVNative.__sp=1;window.__speech=[];
 NVNative.speechAvail=()=>window.__spAvail||'ui';NVNative.micPerm=()=>'yes';
 NVNative.speechStart=()=>{__speech.push('start');if(window.__spAvail==='none')return 'none';
  if(window.__spAvail==='device'||window.__spAvail==='service'){setTimeout(()=>NV_onSpeech('ready',window.__spAvail),50);return 'ok'}
  setTimeout(()=>NV_onSpeech('ui',''),10);return 'ui'};
 NVNative.speechStop=()=>__speech.push('stop');NVNative.speechCancelJs=()=>__speech.push('cancel')}},5);setTimeout(()=>clearInterval(t),5000)})();