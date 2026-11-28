import { readdir, readFile } from "node:fs/promises"
import path from "node:path"

const sourceRoot = path.resolve("src")
const backendRoot = path.resolve("../backend/src/main/java")
const backendRoutes = []
const frontendCalls = []
const methods = new Set(["GET", "POST", "PUT", "PATCH", "DELETE"])

async function filesUnder(directory, extensions) {
  const result = []
  let entries
  try {
    entries = await readdir(directory, { withFileTypes: true })
  } catch {
    return result
  }
  for (const entry of entries) {
    const file = path.join(directory, entry.name)
    if (entry.isDirectory()) result.push(...(await filesUnder(file, extensions)))
    else if (extensions.has(path.extname(file))) result.push(file)
  }
  return result
}

function normalizePath(value) {
  let queryStart = -1
  let expressionDepth = 0
  for (let index = 0; index < value.length; index += 1) {
    if (value.startsWith("${", index)) {
      expressionDepth += 1
      index += 1
    } else if (value[index] === "}" && expressionDepth > 0) expressionDepth -= 1
    else if (value[index] === "?" && expressionDepth === 0) {
      queryStart = index
      break
    }
  }
  let result = (queryStart < 0 ? value : value.slice(0, queryStart)).replace(/\$\{[^}]*\}/g, "*")
  result = result.replace(/\{[^}]*\}/g, "*").replace(/\/+$/, "") || "/"
  return result
}

function compatiblePath(frontendPath, backendPath) {
  const left = frontendPath.split("/").filter(Boolean)
  const right = backendPath.split("/").filter(Boolean)
  return (
    left.length === right.length &&
    left.every(
      (segment, index) => segment === "*" || right[index] === "*" || segment === right[index],
    )
  )
}

for (const file of await filesUnder(backendRoot, new Set([".java"]))) {
  const source = await readFile(file, "utf8")
  const classMapping = source.match(/@RequestMapping\s*\(\s*(?:value\s*=\s*)?"([^"]*)"\s*\)/)
  let base = classMapping?.[1] ?? ""
  base = base.replace(/^\/api\/v1(?=\/|$)/, "")
  const mapping = /@(Get|Post|Put|Patch|Delete)Mapping(?:\s*\(\s*(?:value\s*=\s*)?"([^"]*)"\s*\))?/g
  for (const match of source.matchAll(mapping)) {
    const method = match[1].toUpperCase()
    const suffix = match[2] ?? ""
    backendRoutes.push({
      method,
      path: normalizePath(`${base.replace(/\/$/, "")}/${suffix.replace(/^\//, "")}`),
    })
  }
}

const callPattern =
  /apiClient\.(get|post|put|patch|delete)(?:\s*<[^;]*?>)?\s*\(\s*([`"'])([\s\S]*?)\2/g
for (const file of await filesUnder(sourceRoot, new Set([".ts", ".tsx"]))) {
  const source = await readFile(file, "utf8")
  for (const match of source.matchAll(callPattern)) {
    const rawPath = match[3].trim()
    if (!rawPath.startsWith("/")) continue
    const method = match[1].toUpperCase()
    const requestPath = normalizePath(rawPath)
    frontendCalls.push({
      file: path.relative(process.cwd(), file),
      line: source.slice(0, match.index).split("\n").length,
      method,
      path: requestPath,
      rawPath,
    })
  }
}

const missing = frontendCalls.filter(
  (call) =>
    !backendRoutes.some(
      (route) => route.method === call.method && compatiblePath(call.path, route.path),
    ),
)

if (missing.length) {
  console.error("Frontend API calls with no matching Spring controller mapping:")
  for (const call of missing)
    console.error(` - ${call.file}:${call.line} ${call.method} ${call.rawPath}`)
  process.exitCode = 1
} else {
  console.log(
    `API contract path check passed (${frontendCalls.length} frontend calls matched backend mappings).`,
  )
}
