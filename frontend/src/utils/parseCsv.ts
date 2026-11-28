import { t as tr } from "@/locales/index"
export function parseCsv(text: string): string[][] {
  const rows: string[][] = []
  let row: string[] = [],
    cell = "",
    quoted = false
  const source = text.replace(/^\uFEFF/, "")
  for (let i = 0; i < source.length; i++) {
    const c = source[i]
    if (c === '"') {
      if (quoted && source[i + 1] === '"') {
        cell += '"'
        i++
      } else quoted = !quoted
    } else if (c === "," && !quoted) {
      row.push(cell)
      cell = ""
    } else if ((c === "\n" || c === "\r") && !quoted) {
      if (c === "\r" && source[i + 1] === "\n") i++
      row.push(cell)
      if (row.some((x) => x.trim())) rows.push(row)
      row = []
      cell = ""
    } else cell += c
  }
  if (quoted) throw new Error(tr("CSV has an unclosed quoted field."))
  row.push(cell)
  if (row.some((x) => x.trim())) rows.push(row)
  return rows
}
