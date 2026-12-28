import { useEffect, useState, useRef } from 'react'
export const date = (t) =>
  new Date(t).toLocaleString([], {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  })
export function useReminders(p, language) {
  const [lines, setLines] = useState([])
  const last = useRef(Date.now())
  useEffect(() => {
    if (!p) return
    const controller = new AbortController()
    async function load() {
      try {
        const res = await fetch('/api', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ action: 'quotes', language }),
          signal: controller.signal,
        })
        const { lines = [] } = await res.json()
        const i = Math.floor(Math.random() * lines.length)
        setLines([...lines.slice(i), ...lines.slice(0, i)])
      } catch {
        if (!controller.signal.aborted) setLines([])
      }
    }
    load()
    const refresh = setInterval(load, 3600000)
    return () => {
      controller.abort()
      clearInterval(refresh)
    }
  }, [language, !!p])
  useEffect(() => {
    if (!p || !('Notification' in window)) return
    const timer = setInterval(() => {
      const now = Date.now()
      if (
        Notification.permission !== 'granted' ||
        !p.remindersEnabled ||
        p.quiet?.until > now ||
        now - last.current < p.intervalMinutes * 60000
      )
        return
      const next = p.tasks
        .filter(
          (t) =>
            !t.done &&
            t.dueAt > now &&
            t.dueAt - now <= t.remindBeforeMinutes * 60000,
        )
        .sort((a, b) => a.dueAt - b.dueAt)[0]
      if (next) {
        new Notification(next.title, {
          body:
            'Due ' +
            date(next.dueAt) +
            ' · ' +
            (lines[0] || 'Take the first step.'),
        })
        last.current = now
        if (lines.length) setLines([...lines.slice(1), lines[0]])
      }
    }, 30000)
    return () => clearInterval(timer)
  }, [p, lines])
  return lines[0] || 'One small step is a start.'
}
