import { useState } from 'react'
import { date, useReminders } from './reminders'

function Minutes({ value, max = 1440 }) {
  return (
    <label>
      Minutes
      <input
        name="minutes"
        type="number"
        defaultValue={value}
        required
        min="1"
        max={max}
      />
    </label>
  )
}

export function Planner({
  account,
  setAccount,
  admin,
  api,
  run,
  tab,
  users,
  modal,
  close,
  notify,
  signOut,
  busy,
  refresh,
}) {
  const { id, token, revision, name, planner: p } = account
  const [pending, setPending] = useState(null)
  const session = { id, token, revision }
  const [language, setLanguage] = useState(() =>
    admin ? 'English' : localStorage.language || 'English',
  )
  const quote = useReminders(admin ? null : p, language)
  const task = tab === 'Plan',
    group = task ? 'tasks' : 'notes'
  const list = [...p[group]]
  if (task) list.sort((a, b) => a.done - b.done || a.dueAt - b.dueAt)
  const quiet = p.quiet?.until > Date.now()
  const done = p.tasks.filter((t) => t.done).length
  async function update(change, newName = name) {
    const planner = structuredClone(p)
    change(planner)
    planner.revision++
    const result = await api(admin ? 'edit' : 'write', {
      ...session,
      name: newName,
      planner,
    })
    setAccount({
      ...account,
      name: newName,
      planner,
      revision: result.revision,
    })
  }
  function edit(item) {
    const due = item?.dueAt
    const local = due
      ? new Date(due - new Date(due).getTimezoneOffset() * 60000)
          .toISOString()
          .slice(0, 16)
      : ''
    modal(
      (item ? 'Edit ' : 'New ') + (task ? 'task' : 'note'),
      <>
        <label>
          Title
          <input
            name="title"
            defaultValue={item?.title}
            required={task}
            maxLength={180}
          />
        </label>
        <label>
          {task ? 'Description' : 'Note'}
          <textarea
            name="body"
            defaultValue={item?.description ?? item?.body}
          />
        </label>
        {task && (
          <>
            <label>
              Deadline · defaults to 24 hours
              <input name="due" type="datetime-local" defaultValue={local} />
            </label>
            <div>
              Reminder window
              <Minutes value={item?.remindBeforeMinutes ?? 1440} max={525600} />
            </div>
          </>
        )}
        {item && (
          <button
            type="button"
            className="danger"
            onClick={() => {
              if (confirm('Delete this item permanently?'))
                run(async () => {
                  await update(
                    (doc) =>
                      (doc[group] = doc[group].filter((x) => x.id !== item.id)),
                  )
                  close()
                })
            }}
          >
            Delete
          </button>
        )}
      </>,
      async (d) => {
        const now = Date.now()
        const entry = {
          ...item,
          id: item?.id || crypto.randomUUID(),
          title: d.title.trim(),
        }
        if (!entry.title && (task || !d.body.trim()))
          throw Error('Add a title or note.')
        if (task) {
          const end =
            local === d.due && due
              ? due
              : d.due
                ? new Date(d.due).getTime()
                : now + 86400000
          if (end <= now && end !== due)
            throw Error('Choose a future deadline.')
          Object.assign(entry, {
            createdAt: item ? item.createdAt : now,
            dueAt: end,
            description: d.body,
            done: item?.done ?? false,
            completedAt: item?.completedAt ?? null,
            remindBeforeMinutes: Number(d.minutes),
          })
        } else entry.body = d.body
        await update((doc) => {
          if (item)
            doc[group][doc[group].findIndex((x) => x.id === item.id)] = entry
          else doc[group].unshift(entry)
        })
      },
    )
  }
  function pause() {
    if (quiet) return run(() => update((doc) => (doc.quiet = null)))
    modal(
      'Quiet time',
      <>
        <label>
          Activity
          <input name="label" defaultValue="Rest" required />
        </label>
        <Minutes value={30} />
      </>,
      (d) =>
        update(
          (doc) =>
            (doc.quiet = {
              label: d.label,
              until: Date.now() + Number(d.minutes) * 60000,
              ring: true,
            }),
        ),
    )
  }
  function remove() {
    modal(
      'Permanently delete account?',
      <label>
        Type {name} to confirm
        <input name="check" required />
      </label>,
      async (d) => {
        if (d.check !== name) throw Error('Name does not match.')
        await api(admin ? 'remove' : 'delete', session)
        if (admin) await users()
        else signOut()
      },
      'Delete all cloud data',
    )
  }
  function settings() {
    return (
      <section className="panel stack">
        <h2>{name}</h2>
        <label>
          Account ID
          <input readOnly value={id} />
        </label>
        <p>
          {p.remindersEnabled
            ? 'Check in every ' + p.intervalMinutes + ' minutes'
            : 'Notifications paused'}
        </p>
        <button
          onClick={() =>
            modal(
              'Check-ins',
              <>
                <Minutes value={p.intervalMinutes} />
                <label>
                  <input
                    type="checkbox"
                    name="enabled"
                    defaultChecked={p.remindersEnabled}
                  />{' '}
                  Enable reminders
                </label>
              </>,
              (d) =>
                update((doc) => {
                  doc.intervalMinutes = Number(d.minutes)
                  doc.remindersEnabled = !!d.enabled
                }),
            )
          }
        >
          Reminder preferences
        </button>
        {admin ? (
          <>
            <button
              onClick={() =>
                modal(
                  'Edit name',
                  <label>
                    Name
                    <input
                      name="name"
                      defaultValue={name}
                      required
                      maxLength={80}
                    />
                  </label>,
                  (d) => update(() => {}, d.name),
                )
              }
            >
              Edit name
            </button>
            <button
              onClick={() =>
                modal(
                  'Reset password',
                  <>
                    <label>
                      Password
                      <input
                        name="password"
                        type="password"
                        required
                        minLength={8}
                      />
                    </label>
                    <p>All cloud sessions will be revoked.</p>
                  </>,
                  async (d) => {
                    await api('password', { ...session, ...d })
                    await users()
                  },
                  'Reset and sign out devices',
                )
              }
            >
              Reset password
            </button>
          </>
        ) : (
          <>
            <button
              onClick={() =>
                run(async () => {
                  if (
                    !('Notification' in window) ||
                    (await Notification.requestPermission()) !== 'granted'
                  )
                    throw Error('Notifications unavailable.')
                  notify('Alerts enabled while this tab stays open.')
                })
              }
            >
              Enable browser alerts
            </button>
            <label>
              Quote language
              <select
                value={language}
                onChange={(e) =>
                  setLanguage((localStorage.language = e.target.value))
                }
              >
                {['English', 'Hindi', 'Hinglish', 'Bengali'].map((l) => (
                  <option key={l}>{l}</option>
                ))}
              </select>
            </label>
          </>
        )}
        <button className="danger" onClick={remove}>
          Delete account
        </button>
      </section>
    )
  }
  return (
    <>
      <div className="row">
        <div>
          <small>
            {name} ·{' '}
            {new Date().toLocaleDateString([], {
              weekday: 'long',
              month: 'long',
              day: 'numeric',
            })}
          </small>
          <h1>{task ? 'My tasks' : tab}</h1>
        </div>
        {(task || tab === 'Notes') && (
          <button className="primary" onClick={() => edit()}>
            {task ? '+ New task' : '+ New note'}
          </button>
        )}
      </div>
      <div className="grid">
        <section className="stack">
          {tab === 'Quiet' ? (
            <section className="panel stack">
              <h2>
                {quiet
                  ? p.quiet.label + ' until ' + date(p.quiet.until)
                  : 'Pause reminders'}
              </h2>
              <p>
                Quiet time syncs to Android. Use your phone for a reliable
                wake-up alarm.
              </p>
              <button className="primary" onClick={pause}>
                {quiet ? 'End quiet time' : 'Start quiet time'}
              </button>
            </section>
          ) : tab === 'Settings' ? (
            settings()
          ) : list.length ? (
            list.map((x) => (
              <article key={x.id}>
                {task && (
                  <input
                    type="checkbox"
                    aria-label={'Complete ' + x.title}
                    checked={pending === x.id ? !x.done : x.done}
                    disabled={busy}
                    onChange={() => {
                      setPending(x.id)
                      run(() =>
                        update((doc) => {
                          const t = doc.tasks.find((t) => t.id === x.id)
                          t.done = !t.done
                          t.completedAt = t.done ? Date.now() : null
                        }),
                      ).finally(() => setPending(null))
                    }}
                  />
                )}
                <button onClick={() => edit(x)}>
                  <strong>{x.title}</strong>
                  {x.body ?? x.description}
                  {task && (
                    <small
                      className={
                        !x.done && x.dueAt < Date.now() ? 'danger' : ''
                      }
                    >
                      {x.done
                        ? 'Finished'
                        : x.dueAt < Date.now()
                          ? 'Overdue'
                          : 'Due'}{' '}
                      · {date(x.completedAt || x.dueAt)}
                    </small>
                  )}
                </button>
              </article>
            ))
          ) : (
            <section className="panel stack">
              <h2>
                {task
                  ? 'What would make today count?'
                  : 'A place for your ideas'}
              </h2>
              <p>
                {task
                  ? 'Set a deadline or give yourself 24 hours.'
                  : 'Save a thought and find it on your phone.'}
              </p>
            </section>
          )}
        </section>
        <aside className="stack">
          <section className="panel stack">
            <small>Progress</small>
            <h2>
              {done} of {p.tasks.length} complete
            </h2>
            <progress max={p.tasks.length || 1} value={done} />
            <p>
              {p.tasks.filter((t) => !t.done && t.dueAt < Date.now()).length}{' '}
              overdue
            </p>
          </section>
          {!admin && (
            <section className="panel stack">
              <small>Daily perspective</small>
              <strong>{quote}</strong>
            </section>
          )}
          <section className="panel stack">
            <strong>
              {quiet ? 'Quiet until ' + date(p.quiet.until) : 'Cloud planner'}
            </strong>
            <small>Refresh to see changes made elsewhere.</small>
            <button onClick={refresh}>Refresh</button>
          </section>
        </aside>
      </div>
    </>
  )
}
