export const languages = ['English', 'Hindi', 'Hinglish', 'Bengali']
export async function refresh(db, config, force = false) {
  const { rows } = await db.query(
    'SELECT language, lines, updated FROM sankalp.quotes',
  )
  if (
    !force &&
    languages.every((l) =>
      rows.some(
        (r) => r.language === l && Date.now() - r.updated < 4 * 3600000,
      ),
    )
  )
    return
  const prompt =
    'For each language ' +
    languages.join(', ') +
    ', write 14 original concise productivity nudges, max 75 characters each. Return a JSON object keyed by these exact languages with arrays of strings. Use native script except Hinglish in Latin letters. Alternate dry observational humor, gentle teasing about procrastination and a concrete next action. No slogans or shame. Vary the sentence openings. Theme seed ' +
    Date.now()
  const url =
    'https://generativelanguage.googleapis.com/v1beta/models/' +
    encodeURIComponent(config.model) +
    ':generateContent'
  const r = await fetch(url, {
    method: 'POST',
    signal: AbortSignal.timeout(60000),
    headers: {
      'x-goog-api-key': config.key,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({
      contents: [{ parts: [{ text: prompt }] }],
      generationConfig: { responseMimeType: 'application/json' },
    }),
  })
  if (!r.ok) throw Error('Gemini returned ' + r.status)
  const data = JSON.parse(
    (await r.json()).candidates[0].content.parts.at(-1).text,
  )
  const sets = languages.map((l) => {
    const lines = [...new Set(data[l])].filter(
      (x) =>
        typeof x === 'string' &&
        x.length >= 5 &&
        x.length <= 110 &&
        !/[\r\n]|:\/\//.test(x),
    )
    if (lines.length < 6) throw Error('Incomplete quotes')
    return {
      language: l,
      lines: [
        ...lines,
        ...(rows.find((r) => r.language === l)?.lines || []).filter(
          (x) => !lines.includes(x),
        ),
      ].slice(0, 120),
    }
  })
  await db.query(
    'INSERT INTO sankalp.quotes(language,lines) SELECT * FROM jsonb_to_recordset($1) AS x(language text,lines jsonb) ON CONFLICT(language) DO UPDATE SET lines=excluded.lines,updated=now()',
    [JSON.stringify(sets)],
  )
}
