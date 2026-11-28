import { t as tr } from "@/locales/index"

const CATEGORY_LABELS: Record<string, string> = {
  ORGANIZATION: "Organization update",
  APPLICATION: "Organization application",
  INVITATION: "Organization invitation",
  ISSUER: "Issuer authorization",
  ACCESS: "Learning access",
  CERTIFICATE: "Certificate update",
  BATTLE: "Battle update",
  CONNECTION: "Connection invitation",
  GRADING: "Assignment to grade",
  ASSIGNMENT: "Assignment result",
  PROMOTION: "Promotion update",
  FEEDBACK: "Feedback update",
}

export function notificationCategoryLabel(category: string) {
  return tr(CATEGORY_LABELS[category] ?? category)
}

export function notificationHref(link: string | null | undefined, fallback: string) {
  if (!link || !link.startsWith("/") || link.startsWith("//")) return fallback
  if (link.startsWith("/app/battles/")) return "/app/challenge"
  if (link === "/app/connections") return "/app/privacy"
  return link
}

export function notificationMessage(message: string) {
  const staticMessages: Record<string, string> = {
    "You have an organization invitation. Open the emailed link to accept it.": "You have an organization invitation. Open the emailed link to accept it.",
    "Your organization invitation was resent. Use the latest emailed link.": "Your organization invitation was resent. Use the latest emailed link.",
    "An organizer accepted your invitation": "An organizer accepted your invitation",
    "Your assignment has been graded": "Your assignment has been graded",
    "Organization sent a connection invitation": "Organization sent a connection invitation",
    "Battle rating corrected after moderation": "Battle rating corrected after moderation",
  }
  if (staticMessages[message]) return tr(staticMessages[message])
  if (message.startsWith("Your certificate has been issued: "))
    return tr("Your certificate has been issued: {program}", {
      program: message.slice("Your certificate has been issued: ".length),
    })
  if (message.startsWith("Certificate revoked: "))
    return tr("Certificate revoked: {reason}", {
      reason: message.slice("Certificate revoked: ".length),
    })
  if (message.startsWith("New assignment submission: "))
    return tr("New assignment submission: {title}", {
      title: message.slice("New assignment submission: ".length),
    })
  if (message.startsWith("Promotion scheduled: "))
    return tr("Promotion scheduled: {name}", {
      name: message.slice("Promotion scheduled: ".length),
    })
  if (message.startsWith("Promotion cancelled: "))
    return tr("Promotion cancelled: {name}", {
      name: message.slice("Promotion cancelled: ".length),
    })
  if (message.startsWith("Organization granted ") && message.endsWith(" access"))
    return tr("Organization granted {type} access", {
      type: message.slice("Organization granted ".length, -" access".length),
    })
  return tr(message)
}
