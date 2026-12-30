// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 rampower02
// Builds the two watch apps with Zepp's official compiler (@zeppos/zpm),
// with the same options as "zeus preview".
// Zepp developer mode refuses production packages ("only preview packages are supported").
// Usage: npm install && npm run build
//        npm run store   (production packages for the Zepp store, in dist/)
const fs = require('fs')
const path = require('path')
const JSZip = require('jszip')
const { start } = require('@zeppos/zpm')

const STORE = process.argv[2] === 'store'
const OUT = path.resolve(__dirname, '../android/assets')

async function build(app) {
  const dir = path.join(__dirname, app)
  // Page files run as scripts on the watch: an export crashes them before anything is drawn.
  if (/^\s*export\b/m.test(fs.readFileSync(path.join(dir, 'page/index.js'), 'utf8'))) {
    throw new Error(`${app}/page/index.js must not contain export`)
  }
  fs.rmSync(path.join(dir, 'dist'), { recursive: true, force: true })
  const name = await start({
    path: dir, buildMode: STORE ? 'production' : 'preview', targets: [], sources: [], jsc: 'bin',
    png2vg: true, resize: true, prune: true, compress: true, ip: false,
    'build-in-tmp': true, legacyZpkName: false,
  })
  if (!name) throw new Error(`${app}: build failed`)
  if (STORE) {
    const { appName, version } = JSON.parse(fs.readFileSync(path.join(dir, 'app.json'), 'utf8')).app
    const file = `${appName.replace(/ /g, '-')}-${version.name}.zab`
    fs.mkdirSync(path.join(__dirname, 'dist'), { recursive: true })
    fs.copyFileSync(path.join(dir, 'dist', name), path.join(__dirname, 'dist', file))
    console.log(`OK dist/${file}`)
    return
  }
  const zab = await JSZip.loadAsync(fs.readFileSync(path.join(dir, 'dist', name)))
  const zpks = Object.keys(zab.files).filter((f) => f.endsWith('.zpk'))
  if (zpks.length !== 1) throw new Error(`${app}: expected 1 zpk, found ${zpks.length}`)
  fs.mkdirSync(OUT, { recursive: true })
  fs.writeFileSync(path.join(OUT, `${app}.zip`), await zab.file(zpks[0]).async('nodebuffer'))
  console.log(`OK ${app}.zip`)
}

;(async () => {
  for (const app of ['nav', 'camera']) await build(app)
})().catch((e) => { console.error(e); process.exit(1) })
