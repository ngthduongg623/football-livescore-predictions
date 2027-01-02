// Offline inventory only. Never publish unverified names or matchday squads as registrations.
import { readFileSync, readdirSync, mkdirSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const backend = fileURLToPath(new URL('../backend/', import.meta.url))
const cache = join(backend, 'target/highlightly-check')
const drafts = join(backend, 'target/registration-drafts')
const read = path => JSON.parse(readFileSync(path, 'utf8'))
const files = readdirSync(cache)
const catalog = read(join(backend, 'src/main/resources/highlightly/seasons.json'))
mkdirSync(drafts, {recursive: true})

for (const {leagueId, current, previous} of catalog) {
  for (const year of [current, previous]) {
    const key = `leagueId=${leagueId}&season=${year}`
    const clubs = new Map()
    function check(league) {
      if (league.id !== leagueId || league.season !== year) throw Error('Wrong scope: ' + key)
    }
    function add({id, name}) {
      if (!Number.isSafeInteger(id) || id <= 0 || !name?.trim()) throw Error('Invalid team: ' + key)
      if (clubs.has(id) && clubs.get(id) !== name) throw Error('Conflicting names: ' + key + '/' + id)
      clubs.set(id, name)
    }
    const table = read(join(cache, 'standings_' + key + '.json'))
    check(table.league)
    for (const group of table.groups) for (const row of group.standings) add(row.team)
    const ranked = clubs.size
    // Include observed playoff opponents, even when absent from the main table.
    for (const file of files.filter(f => f === 'matches_' + key + '.json' ||
        (f.startsWith('matches_' + key + '&offset=') && f.endsWith('.json')))) {
      for (const game of read(join(cache, file)).data) {
        check(game.league)
        add(game.homeTeam)
        add(game.awayTeam)
      }
    }
    const teams = [...clubs].map(([teamId, club]) => ({
      teamId, club, league: table.league.name, aliasEvidence: null, noticeCount: null, notices: []
    }))
    const file = `${leagueId}-${year}.json`
    try {
      writeFileSync(join(drafts, file), JSON.stringify({leagueId, year, through: null, teams}, null, 2) + '\n',
        {flag: 'wx'})
      console.log(file, ranked, 'ranked,', teams.length - ranked, 'additional candidates')
    } catch (err) {
      if (err.code !== 'EEXIST') throw err
      console.log(file, 'already exists, kept unchanged')
    }
  }
}
