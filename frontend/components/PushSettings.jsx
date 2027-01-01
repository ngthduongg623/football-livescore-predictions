'use client'
import {useEffect,useRef,useState} from 'react'
import {supported,request,save} from '../lib/push'

export default function PushSettings({viewId}){
  const sequence=useRef(0)
  const pending=useRef(null)
  const [device,setDevice]=useState()
  const [config,setConfig]=useState()
  const [time,setTime]=useState('07:00')
  const [error,setError]=useState('')
  const [busy,setBusy]=useState(false)
  const [refresh,reload]=useState(0)
  const [permission,setPermission]=useState('')
  useEffect(()=>{
    if(!supported()){setPermission('unsupported');return}
    let active=true,timer
    function load(){
      clearTimeout(timer)
      const current=++sequence.current
      setPermission(Notification.permission)
      Promise.all([request('push/config'),request('push/device')]).then(([cfg,state])=>{
        if(!active || current!==sequence.current)return
        setConfig(cfg)
        setDevice(state)
        setTime(state.guestTime || '07:00')
        if(state.pending){
          pending.current=state.generation
          timer=setTimeout(load,1500)
        }else{
          setError(pending.current===state.generation?'Xác nhận đã hết hạn. Hãy thử lại.':'')
          pending.current=null
        }
      }).catch(()=>{if(active)setError('Không thể tải trạng thái thông báo.')})
    }
    load()
    window.addEventListener('push-change',load)
    window.addEventListener('focus',load)
    return ()=>{
      active=false
      clearTimeout(timer)
      window.removeEventListener('push-change',load)
      window.removeEventListener('focus',load)
    }
  },[viewId,refresh])
  async function submit(enabled){
    sequence.current++
    setBusy(true)
    setError('')
    try{
      const result=await save(device,enabled,time,viewId,config)
      setDevice(result)
      if(result.pending){
        pending.current=result.generation
        reload(n=>n+1)
      }else pending.current=null
    }catch(e){
      setTime(device.guestTime || '07:00')
      setError(e.message || 'Không thể lưu. Hãy thử lại.')
      if(device.pending)reload(n=>n+1)
    }
    finally{setBusy(false);setPermission(Notification.permission)}
  }
  if(permission==='unsupported')return <p>Trình duyệt không hỗ trợ thông báo đẩy. Hãy dùng trình duyệt hỗ trợ Web Push qua HTTPS.</p>
  const blocked=permission==='denied'
  const on=device?.enabled && permission==='granted'
  return <>
    {error && <p role="alert">{error} <button onClick={()=>reload(n=>n+1)}>Thử lại</button></p>}
    {blocked && !error && <p>Đã chặn thông báo. Hãy cấp quyền trong cài đặt trang web của trình duyệt.</p>}
    {config && !config.supported && <p>Máy chủ chưa bật dịch vụ thông báo đẩy.</p>}
    {device && <>
      <p role="status">{busy?'Đang lưu…':device.pending?'Đang chờ xác nhận trên thiết bị…':on?'Đang bật':'Đang tắt'}</p>
      {!viewId && <p><label>Giờ nhận bản tin (Việt Nam) <input type="time" required value={time}
        disabled={busy || device.pending} onChange={e=>setTime(e.target.value)}/></label></p>}
      {on && !viewId && !device.pending && <button disabled={busy||!time||time===device.guestTime}
        onClick={()=>submit(true)}>Lưu giờ nhận</button>}{' '}
      {device.enabled || device.pending ? <button disabled={busy} onClick={()=>submit(false)}>Tắt thông báo đẩy</button> :
        <button disabled={!config?.supported || busy || blocked || (!viewId && !time)}
          onClick={()=>submit(true)}>Bật thông báo đẩy</button>}
    </>}
  </>
}
