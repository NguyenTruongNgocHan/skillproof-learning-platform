import { readdir, readFile } from "node:fs/promises"
import path from "node:path"

const featureRoot = "src/features"
const roots = ["src/api", featureRoot]
const expectedFeatureGroups = new Set(["admin", "learner", "organizer", "shared"])
const violations = []
const apiFile = /(?:^|[/\\])api[/\\].*\.(?:ts|tsx)$/
const forbidden =
  /from\s+["'](?:react|react-dom|@\/features\/[^"']+\/(?:components|pages|hooks)(?:\/|["']))/

async function walk(directory) {
  let entries
  try {
    entries = await readdir(directory, { withFileTypes: true })
  } catch {
    return
  }
  for (const entry of entries) {
    const file = path.join(directory, entry.name)
    if (entry.isDirectory()) await walk(file)
    else if (apiFile.test(file)) {
      const source = await readFile(file, "utf8")
      if (forbidden.test(source)) violations.push(path.relative(process.cwd(), file))
    }
  }
}

const featureEntries = await readdir(featureRoot, { withFileTypes: true })
const actualFeatureGroups = new Set(featureEntries.filter((entry) => entry.isDirectory()).map((entry) => entry.name))
for (const group of expectedFeatureGroups) {
  if (!actualFeatureGroups.has(group)) violations.push(`${featureRoot}/${group} (required role group missing)`)
}
for (const group of actualFeatureGroups) {
  if (!expectedFeatureGroups.has(group)) violations.push(`${featureRoot}/${group} (place feature under a role or shared group)`)
}

for (const root of roots) await walk(root)
if (violations.length) {
  console.error("Frontend architecture check failed:")
  for (const file of violations) console.error(` - ${file}`)
  process.exitCode = 1
} else {
  console.log("Frontend role-first architecture check passed.")
}
