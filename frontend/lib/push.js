const root='/api/v1/'
export function supported(){
  return !!(window.isSecureContext && navigator.serviceWorker && window.Notification && window.PushManager)
}
export async function request(path,body,viewId){
  const options={cache:'no-store',credentials:'same-origin',redirect:'error'}
  if(body){
    const csrf=await request('auth/csrf')
    options.headers={'Content-Type':'application/json','X-XSRF-TOKEN':csrf.token}
    if(viewId)options.headers['X-Session-View']=viewId
    options.method=path==='push/device'?'PUT':'POST'
    options.body=JSON.stringify(body)
  }
  const response=await fetch(root+path,options)
  if(response.status===204)return
  const result=await response.json().catch(()=>null)
  if(!response.ok || !result?.data)throw new Error(result?.error?.message || 'Không thể xác nhận thiết bị.')
  return result.data
}
export async function bind(viewId){
  if(!supported() || Notification.permission!=='granted')return
  const registration=await navigator.serviceWorker.getRegistration('/')
  if(!registration)return
  const device=await request('push/device')
  if(device.enabled && !device.bound){
    await request('push/device/bind',{generation:device.generation},viewId)
    window.dispatchEvent(new Event('push-change'))
  }
}
export function clearNotifications(off=false){
  if(typeof navigator!=='undefined')navigator.serviceWorker?.controller?.postMessage(off?'push-off':'session-change')
}
export async function save(device,enabled,guestTime,viewId,config){
  const body={generation:device.generation,enabled,guestTime:viewId?null:guestTime}
  if(enabled && !device.enabled){
    const permission=await Notification.requestPermission()
    if(permission!=='granted')throw new Error(permission==='denied'?'Trình duyệt đã chặn thông báo. Hãy cấp quyền trong cài đặt trang web.':'Chưa cấp quyền.')
    await navigator.serviceWorker.register('/sw.js',{scope:'/'})
    const reg=await navigator.serviceWorker.ready
    const subscription=await reg.pushManager.getSubscription() || await reg.pushManager.subscribe({
      userVisibleOnly:true,applicationServerKey:config.publicKey,
    })
    body.subscription=subscription.toJSON()
  }
  const saved=await request('push/device',body,viewId)
  if(!enabled){
    clearNotifications(true)
    const reg=await navigator.serviceWorker.getRegistration('/').catch(()=>null)
    if(reg)await reg.pushManager.getSubscription().then(sub=>sub?.unsubscribe()).catch(()=>{})
  }
  return saved
}
