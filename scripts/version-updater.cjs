/**
 * Release-version updater for app/build.gradle.kts.
 *
 * commit-and-tag-version reads the current versionName and writes the new one.
 * Android also requires a monotonically increasing versionCode, so every bump
 * increments it by one.
 */
const VERSION_NAME = /^(\s*versionName\s*=\s*)"([^"]+)"/m
const VERSION_CODE = /^(\s*versionCode\s*=\s*)(\d+)/m

function readVersion(contents) {
  const match = contents.match(VERSION_NAME)
  if (!match) throw new Error("versionName not found in app/build.gradle.kts")
  return match[2]
}

function writeVersion(contents, version) {
  const codeMatch = contents.match(VERSION_CODE)
  if (!codeMatch) throw new Error("versionCode not found in app/build.gradle.kts")
  const nextCode = Number(codeMatch[2]) + 1

  return contents
    .replace(VERSION_NAME, `$1"${version}"`)
    .replace(VERSION_CODE, `$1${nextCode}`)
}

module.exports = { readVersion, writeVersion }
