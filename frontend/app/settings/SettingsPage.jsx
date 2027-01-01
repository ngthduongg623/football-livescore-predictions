'use client'

import { useContext } from 'react'
import ThemeSettings from '../../components/ThemeSettings'
import PushSettings from '../../components/PushSettings'
import EventPreferences from '../../components/EventPreferences'
import Shell from '../../components/Shell'
import { Favorites } from '../../lib/favorites'
import styles from './settings.module.css'

export default function SettingsPage() {
  const account = useContext(Favorites)
  return (
    <Shell>
      <div className={styles.settings}>
        <h1>Cài đặt</h1>
        <p>Các lựa chọn trên thiết bị này</p>
        <section className="panel" aria-labelledby="appearance">
          <h2 id="appearance">Giao diện</h2>
          <ThemeSettings/>
        </section>
        <section className="panel" aria-labelledby="push">
          <h2 id="push">Thông báo đẩy</h2>
          <PushSettings key={account?.viewId ?? "guest"} viewId={account?.viewId}/>
        </section>
        {account?.viewId && (
          <section className="panel" aria-labelledby="events">
            <h2 id="events">Sự kiện yêu thích</h2>
            <EventPreferences account={account} key={account.viewId} />
          </section>
        )}
      </div>
    </Shell>
  )
}
