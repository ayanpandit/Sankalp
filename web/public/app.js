const $ = (s) => document.querySelector(s)
const main = $('main'),
  nav = $('nav'),
  dialog = $('dialog')
const admin = location.pathname === '/admin'
const languages = ['English', 'Hindi', 'Hinglish', 'Bengali']
let language = admin ? 'English' : localStorage.language || 'English'
let quotes = []
async function loadQuotes() {
  if (admin) return
  try {
    const current = language
    const feed = await api('quotes', { language })
    if (current !== language) return
    quotes = feed.lines
    for (let i = quotes.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1))
      const tmp = quotes[i]
      quotes[i] = quotes[j]
      quotes[j] = tmp
    }
    const line = document.querySelector('#quote')
    if (line && quotes.length)
      line.textContent = quotes[0]
  } catch {
    quotes = []
  }
}
let key = '',
  account = null,
  directory,
  tab = 'Plan',
  notice,
  saving = false
const esc = (s) =>
  String(s ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
const date = (t) =>
  new Date(t).toLocaleString([], {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  })
const field = (label, name, value = '', type = 'text', extra = '') =>
  `<label>${label}<input name="${name}" type="${type}" value="${esc(value)}" ${extra}></label>`
const button = (label, action, style = '') =>
  `<button type="button" class="${style}" data-action="${action}">${label}</button>`
const submit = (text) => `<button class="primary">${text}</button>`
const password = () =>
  field('Password', 'password', '', 'password', 'required minlength="8"')
function notify(message) {
  clearTimeout(notice)
  const el = $('output')
  const parent = dialog.open ? dialog : document.body
  parent.append(el)
  el.textContent = message
  el.hidden = false
  notice = setTimeout(() => (el.hidden = true), 5500)
}
async function api(action, data = {}) {
  const response = await fetch(admin ? '/manage' : '/api', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...data, action, admin: key }),
  })
  const result = await response.json()
  if (result.error) throw Error(result.error)
  return result
}
async function run(fn) {
  if (saving) return
  saving = true
  document.querySelectorAll('button').forEach((b) => (b.disabled = true))
  try {
    await fn()
  } catch (e) {
    notify(e.message)
    renderIfNeeded()
  } finally {
    saving = false
    document.querySelectorAll('button').forEach((b) => (b.disabled = false))
  }
}
function renderIfNeeded() {
  if (account && !dialog.open) render()
}
function login(create = false) {
  main.innerHTML = `<section class="login"><div class="hero"><b>${admin ? 'ADMINISTRATION' : 'DAILY PLANNER'}</b><h1>${admin ? 'Manage your<br>workspace.' : 'One day<br>at a time.'}</h1></div>
  <form><h2>${admin ? 'Admin sign in' : create ? 'Create your account' : 'Welcome back'}</h2>
  ${
    admin
      ? field('Admin token', 'secret', '', 'password', 'required')
      : `
  <div class="tabs">${button('Sign in', 'login', create ? '' : 'active')}${button('Create account', 'create', create ? 'active' : '')}</div>
  ${create ? '<p>Save your ID for future sign-ins. The administrator can view and edit synced tasks and notes.</p>' : field('Account ID', 'id', '', 'text', 'required')}
  ${password()}<small>8 characters minimum, up to 64 UTF-8 bytes.</small>`
  }
  ${submit(admin ? 'Unlock console' : create ? 'Create account' : 'Open planner →')}</form></section>`
  $('main form').onsubmit = (e) => {
    e.preventDefault()
    const data = Object.fromEntries(new FormData(e.target))
    run(async () => {
      if (admin) {
        key = data.secret
        await users()
      } else {
        account = await api(create ? 'create' : 'restore', data)
        sessionStorage.setItem('session', JSON.stringify(session()))
        render()
        if (create)
          modal(
            'Save your account ID',
            `<p>Copy this ID before leaving. You need it with your password to sign in again.</p><input readonly value="${esc(account.id)}">`,
            null,
          )
      }
      $('#out').hidden = false
    })
  }
}
const session = () => ({
  id: account.id,
  token: account.token,
  revision: account.revision,
})
async function users() {
  directory = await api('list')
  account = null
  tab = 'Plan'
  nav.innerHTML = button('Database & Gemini', 'config')
  main.innerHTML = `<div class="stack"><div class="row"><h1>Accounts</h1>${button('Refresh', 'users')}</div>
  <small>${esc(directory.host)} · ${directory.users.length} profiles</small>
  <input type="search" placeholder="Find by name or ID" aria-label="Find account"><section class="stack"></section></div>`
  const search = $('main input')
  search.oninput = () => {
    $('main section').innerHTML =
      directory.users
        .map((u, i) =>
          (u.name + ' ' + u.id)
            .toLowerCase()
            .includes(search.value.toLowerCase())
            ? `<article>${button(`<strong>${esc(u.name)} · ${u.tasks} tasks</strong><small>${esc(u.id)}</small>`, 'open-' + i)}</article>`
            : '',
        )
        .join('') || '<p>No matching accounts.</p>'
  }
  search.oninput()
}
function modal(title, content, save, caption = 'Save changes') {
  const form = $('dialog form')
  form.innerHTML = `<h2>${title}</h2>${content}<div class="row">${button(save ? 'Cancel' : 'Done', 'close')}${save ? submit(caption) : ''}</div>`
  form.onsubmit = (e) => {
    e.preventDefault()
    const data = Object.fromEntries(new FormData(form))
    run(async () => {
      await save?.(data)
      dialog.close()
    })
  }
  dialog.showModal()
}
async function update(change) {
  const planner = structuredClone(account.planner)
  change(planner)
  planner.revision++
  const result = await api(admin ? 'edit' : 'write', {
    ...session(),
    name: account.name,
    planner,
  })
  Object.assign(account, { planner, revision: result.revision })
  render()
}
function editor(group, i) {
  const task = group === 'tasks',
    item = account.planner[group][i],
    due = item?.dueAt
  const local = due
    ? new Date(due - new Date(due).getTimezoneOffset() * 60000)
        .toISOString()
        .slice(0, 16)
    : ''
  modal(
    (item ? 'Edit ' : 'New ') + (task ? 'task' : 'note'),
    field(
      'Title',
      'title',
      item?.title,
      'text',
      task ? 'required maxlength="180"' : 'maxlength="180"',
    ) +
      `<label>${task ? 'Description' : 'Note'}<textarea name="body">${esc(item?.description ?? item?.body)}</textarea></label>` +
      (task
        ? field(
            'Deadline · defaults to 24 hours',
            'due',
            local,
            'datetime-local',
          ) +
          field(
            'Reminder window in minutes',
            'window',
            item?.remindBeforeMinutes ?? 1440,
            'number',
            'required min="1" max="525600"',
          )
        : '') +
      (item ? button('Delete', 'remove-' + i, 'danger') : ''),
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
        if (end <= now && end !== due) throw Error('Choose a future deadline.')
        Object.assign(entry, {
          createdAt: item ? item.createdAt : now,
          dueAt: end,
          description: d.body,
          done: item?.done ?? false,
          completedAt: item?.completedAt ?? null,
          remindBeforeMinutes: Number(d.window),
        })
      } else entry.body = d.body
      await update((p) => {
        if (item) p[group][i] = entry
        else p[group].unshift(entry)
      })
    },
  )
}
const group = () => (tab === 'Notes' ? 'notes' : 'tasks')
function render() {
  const p = account.planner,
    done = p.tasks.filter((t) => t.done).length,
    total = p.tasks.length
  const quiet = p.quiet?.until > Date.now()
  nav.innerHTML =
    (admin ? button('Accounts', 'users') : '') +
    ['Plan', 'Notes', 'Quiet', 'Settings']
      .map((t) => button(t, t, tab === t ? 'active' : ''))
      .join('')
  let content = ''
  if (tab === 'Quiet') {
    content = `<section class="panel stack"><h2>${quiet ? esc(p.quiet.label) + ' until ' + date(p.quiet.until) : 'Pause reminders'}</h2>
      <p>Quiet time syncs to your Android planner. Use the phone app for a reliable wake-up alarm.</p>
      ${button(quiet ? 'End quiet time' : 'Start quiet time', quiet ? 'end' : 'quiet', 'primary')}</section>`
  } else if (tab === 'Settings') {
    content = `<section class="panel stack"><h2>${esc(account.name)}</h2><small>Account ID</small><input readonly value="${esc(account.id)}">
      <p>${p.remindersEnabled ? 'Check in every ' + p.intervalMinutes + ' minutes' : 'Notifications paused'}</p>
      ${button('Reminder preferences', 'interval')}
      ${admin ? button('Edit name', 'rename') + button('Reset password', 'password') : button('Enable browser alerts', 'alerts') + button('Quote language · ' + esc(language), 'language')}
      ${button('Delete account', 'delete', 'danger')}</section>`
  } else {
    const tasks = tab === 'Plan'
    const list = p[group()].map((x, i) => ({ x, i }))
    if (tasks) list.sort((a, b) => a.x.done - b.x.done || a.x.dueAt - b.x.dueAt)
    content =
      list
        .map(
          ({ x, i }) => `<article>
      ${tasks ? `<input aria-label="Complete ${esc(x.title)}" type="checkbox" data-index="${i}" ${x.done ? 'checked' : ''}>` : ''}
      ${button(`<strong>${esc(x.title)}</strong>${esc(x.body ?? x.description)}${tasks ? `<small class="${!x.done && x.dueAt < Date.now() ? 'danger' : ''}">${x.done ? 'Finished' : x.dueAt < Date.now() ? 'Overdue' : 'Due'} · ${date(x.completedAt || x.dueAt)}</small>` : ''}`, 'edit-' + i)}
      </article>`,
        )
        .join('') ||
      `<section class="panel stack"><h2>${tasks ? 'What would make today count?' : 'A place for your ideas'}</h2><p>${tasks ? 'Set a deadline or give yourself 24 hours.' : 'Save a thought and find it on your phone.'}</p></section>`
  }
  main.innerHTML = `<div class="row"><div><small>${esc(account.name)} · ${new Date().toLocaleDateString([], { weekday: 'long', month: 'long', day: 'numeric' })}</small><h1>${tab === 'Plan' ? 'My tasks' : tab}</h1></div>
    ${['Plan', 'Notes'].includes(tab) ? button(tab === 'Plan' ? '+ New task' : '+ New note', 'new', 'primary') : ''}</div>
    <div class="grid"><section class="stack">${content}</section><aside class="stack"><section class="panel stack"><small>Progress</small><h2>${done} of ${total} complete</h2>
    <progress max="${total || 1}" value="${done}"></progress><p>${p.tasks.filter((t) => !t.done && t.dueAt < Date.now()).length} overdue</p></section>
    ${admin ? '' : '<section class="panel stack"><small>Daily perspective</small><strong id="quote">One small step is a start.</strong></section>'}<section class="panel stack"><strong>${quiet ? 'Quiet until ' + date(p.quiet.until) : 'Cloud planner'}</strong><small>Changes save automatically when you submit. Refresh to see changes made elsewhere.</small>${button('Refresh', 'reload')}</section></aside></div>`
  if (!admin) {
    if (!quotes.length) loadQuotes()
    else $('#quote').textContent = quotes[0]
  }
}
async function handle(action) {
  if (action === 'language')
    return modal(
      'Quote language',
      '<select name="language">' +
        languages
          .map(
            (l) =>
              '<option ' +
              (l === language ? 'selected' : '') +
              '>' +
              l +
              '</option>',
          )
          .join('') +
        '</select>',
      async (d) => {
        language = localStorage.language = d.language
        await loadQuotes()
        render()
      },
    )
  const [a, index] = action.split('-'),
    i = Number(index)
  if (a === 'close') return dialog.close()
  if (a === 'login' || a === 'create') return login(a === 'create')
  if (a === 'users') return users()
  if (a === 'open' || a === 'reload') {
    const params = a === 'open' ? { id: directory.users[i].id } : session()
    account = { ...params, ...(await api(admin ? 'open' : 'read', params)) }
    return render()
  }
  if (a === 'config')
    return modal(
      'Database and Gemini',
      `<small>Current host · ${esc(directory.host)}. Leave secrets blank to keep existing values. Switching servers does not migrate data.</small>` +
        field('Provisioned Neon owner URL', 'url', '', 'password') +
        field('Gemini model', 'model', directory.model, 'text', 'required') +
        field('New Gemini key', 'key', '', 'password'),
      async (data) => {
        await api('configure', data)
        await users()
      },
      'Test and apply',
    )
  if (a === 'edit' || a === 'new') return editor(group(), i)
  if (a === 'remove' && confirm('Delete this item permanently?')) {
    await update((p) => p[group()].splice(i, 1))
    return dialog.close()
  }
  if (a === 'remove') return
  if (a === 'end') return update((p) => (p.quiet = null))
  if (a === 'quiet')
    return modal(
      'Quiet time',
      field('Activity', 'label', 'Rest', 'text', 'required') +
        field(
          'Minutes',
          'minutes',
          30,
          'number',
          'required min="1" max="1440"',
        ),
      (d) =>
        update(
          (p) =>
            (p.quiet = {
              label: d.label,
              until: Date.now() + Number(d.minutes) * 60000,
              ring: true,
            }),
        ),
    )
  if (a === 'interval')
    return modal(
      'Check-ins',
      field(
        'Minutes',
        'interval',
        account.planner.intervalMinutes,
        'number',
        'required min="1" max="1440"',
      ) +
        `<label><input type="checkbox" name="enabled" ${account.planner.remindersEnabled ? 'checked' : ''}> Enable reminders</label>`,
      (d) =>
        update((p) => {
          p.intervalMinutes = Number(d.interval)
          p.remindersEnabled = !!d.enabled
        }),
    )
  if (a === 'rename')
    return modal(
      'Edit name',
      field('Name', 'name', account.name, 'text', 'required maxlength="80"'),
      async (d) => {
        const r = await api('edit', {
          ...session(),
          name: d.name,
          planner: account.planner,
        })
        account.name = d.name
        account.revision = r.revision
        render()
      },
    )
  if (a === 'password')
    return modal(
      'Reset password',
      password() + '<p>All existing cloud sessions will be revoked.</p>',
      async (d) => {
        await api('password', { ...session(), ...d })
        await users()
      },
      'Reset and sign out devices',
    )
  if (a === 'delete')
    return modal(
      'Permanently delete account?',
      field(
        'Type ' + esc(account.name) + ' to confirm',
        'check',
        '',
        'text',
        'required',
      ),
      async (d) => {
        if (d.check !== account.name) throw Error('Name does not match.')
        await api(admin ? 'remove' : 'delete', session())
        if (admin) await users()
        else signOut()
      },
      'Delete all cloud data',
    )
  if (a === 'alerts') {
    if (
      !('Notification' in window) ||
      (await Notification.requestPermission()) !== 'granted'
    )
      throw Error('Notifications unavailable.')
    return notify('Alerts enabled while this tab stays open.')
  }
  tab = a
  render()
}
function signOut() {
  if (!admin) sessionStorage.removeItem('session')
  location.reload()
}
$('#out').onclick = signOut
document.addEventListener('click', (e) => {
  const a = e.target.closest('[data-action]')?.dataset.action
  if (a) run(() => handle(a))
})
main.onchange = (e) => {
  if (e.target.dataset.index !== undefined)
    run(() =>
      update((p) => {
        const t = p.tasks[Number(e.target.dataset.index)]
        t.done = e.target.checked
        t.completedAt = t.done ? Date.now() : null
      }),
    )
}
let last = Date.now()
setInterval(() => {
  if (
    admin ||
    !account ||
    !('Notification' in window) ||
    Notification.permission !== 'granted'
  )
    return
  const p = account.planner,
    now = Date.now()
  if (
    !p.remindersEnabled ||
    p.quiet?.until > now ||
    now - last < p.intervalMinutes * 60000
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
        (quotes.shift() || 'Take the first step.'),
    })
    last = now
    if (!quotes.length) loadQuotes()
  }
}, 30000)
login()
if (!admin && sessionStorage.session) {
  const saved = JSON.parse(sessionStorage.session)
  run(async () => {
    account = { ...saved, ...(await api('read', saved)) }
    $('#out').hidden = false
    render()
  })
}
