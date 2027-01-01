'use client'
import {useEffect,useState} from 'react'
import {themeKey,saveTheme} from '../lib/theme'

export default function ThemeSettings(){
  const [theme,setTheme]=useState('light')
  const [error,setError]=useState(false)
  useEffect(()=>{
    setTheme(document.documentElement.dataset.theme || 'light')
    function sync(event){
      if(event.key!==themeKey && event.key!==null)return
      const value=event.newValue==='dark'?'dark':'light'
      document.documentElement.dataset.theme=value
      setTheme(value)
    }
    window.addEventListener('storage',sync)
    return ()=>window.removeEventListener('storage',sync)
  },[])
  function choose(value){
    try{saveTheme(value);setTheme(value);setError(false)}
    catch{setError(true)}
  }
  return <>
    <div className="themeChoices" role="radiogroup" aria-labelledby="appearance">
      {['light','dark'].map(value=><label key={value}>
        <input type="radio" name="theme" checked={theme===value} onChange={()=>choose(value)}/>
        {value==='light'?'Sáng':'Tối'}
      </label>)}
    </div>
    {error && <p role="alert">Không thể lưu giao diện. Vẫn giữ lựa chọn trước đó.</p>}
  </>
}
