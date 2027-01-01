// Store only opaque identifiers until their expiry. Never cache responses or messages.
const api = '/api/v1/'
async function data(path, body) {
  const options = {credentials:'same-origin',cache:'no-store',redirect:'error'}
  if (body) {
    const csrf = await data('auth/csrf')
    options.method = 'POST'
    options.headers = {'Content-Type':'application/json','X-XSRF-TOKEN':csrf.token}
    options.body = JSON.stringify(body)
  }
  const response = await fetch(api+path,options)
  if (!response.ok) throw new Error('Unavailable')
  if (response.status !== 204) return (await response.json()).data
}

async function first(tag, expiry) {
  const db = await new Promise((resolve,reject)=>{
    const req=indexedDB.open('football-receipts',1)
    req.onupgradeneeded=()=>req.result.createObjectStore('seen')
    req.onsuccess=()=>resolve(req.result)
    req.onerror=()=>reject(req.error)
  })
  try {
    return await new Promise((resolve,reject)=>{
      const tx=db.transaction('seen','readwrite')
      const store=tx.objectStore('seen')
      const cursor=store.openCursor()
      let fresh=false
      cursor.onsuccess=()=>{
        const row=cursor.result
        if(row){
          if(row.value<=Date.now())row.delete()
          row.continue()
        }else{
          const found=store.get(tag)
          found.onsuccess=()=>{
            if(!found.result){fresh=true;store.put(expiry,tag)}
          }
        }
      }
      tx.oncomplete=()=>resolve(fresh)
      tx.onabort=()=>reject(tx.error)
    })
  } finally {db.close()}
}

let epoch=0
async function receive(payload){
  const current=epoch
  if(payload.challenge){
    await data('push/device/confirm',{challenge:payload.challenge})
    await self.registration.showNotification('Đã bật thông báo đẩy',{tag:'push-confirm',data:{url:'/settings'}})
    return
  }
  if(!/^[a-f0-9-]{36}$/.test(payload.id))return
  const item=await data('push/deliveries/'+payload.id)
  const expiry=Date.parse(item.expiresAt)
  if(item.tag!==payload.id || !(expiry>Date.now()) || !await first(item.tag,expiry))return
  if(current!==epoch || Date.now()>=expiry)return
  await self.registration.showNotification(item.title,{
    body:item.body,tag:item.tag,data:{url:item.url,personal:item.personal}
  })
  if(current!==epoch)await clearPrivate()
}
async function clearPrivate(all=false){
  for(const item of await self.registration.getNotifications()){
    if(all || item.data?.personal)item.close()
  }
}
self.addEventListener('install',event=>event.waitUntil(self.skipWaiting()))
self.addEventListener('activate',event=>event.waitUntil(self.clients.claim()))
self.addEventListener('push',event=>event.waitUntil(receive(event.data.json()).catch(()=>{})))
self.addEventListener('message',event=>{
  if(['session-change','push-off'].includes(event.data)){
    epoch++
    event.waitUntil(clearPrivate(event.data==='push-off'))
  }
})
self.addEventListener('notificationclick',event=>{
  event.notification.close()
  const url=new URL(event.notification.data?.url || '/',self.location.origin)
  if(url.origin===self.location.origin && ['/','/settings','/notifications'].includes(url.pathname))
    event.waitUntil(self.clients.openWindow(url.href))
})
