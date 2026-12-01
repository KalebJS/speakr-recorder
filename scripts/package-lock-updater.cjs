/**
 * Keeps package-lock.json's root version in sync with package.json.
 * npm stores the root package version twice: at the top level and under
 * packages[""].
 */
function readVersion(contents) {
  return JSON.parse(contents).version
}

function writeVersion(contents, version) {
  const data = JSON.parse(contents)
  data.version = version
  if (data.packages && data.packages[""]) data.packages[""].version = version
  return `${JSON.stringify(data, null, 2)}\n`
}

module.exports = { readVersion, writeVersion }
