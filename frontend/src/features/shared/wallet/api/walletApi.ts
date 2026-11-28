import { t as tr } from "@/locales/index"
import { apiClient } from "@/api/client/apiClient"

export interface WalletProvider { request: (input: { method: string; params?: unknown[] }) => Promise<unknown> }
declare global { interface Window { ethereum?: WalletProvider } }
export interface WalletChallenge { walletId: string; chainId: string | number; walletAddress: string; challenge: string; expiresInSeconds: number }
export interface TransactionIntent { operationId: string; walletAddress: string; chainId: string | number; transaction: { from: string; to: string; data: string; value?: string; chainId: string | number; [key: string]: unknown } }
const enc = encodeURIComponent

export const walletApi = {
  createApplication: (organizationId: string) => apiClient.post<{ applicationId: string }>(`/organizations/${enc(organizationId)}/issuer-applications`),
  addEvidence: (applicationId: string, mediaAssetId: string, evidenceType: string) => apiClient.post(`/issuer-applications/${enc(applicationId)}/evidence`, { mediaAssetId, evidenceType }),
  submitApplication: (applicationId: string) => apiClient.post<{ status: string }>(`/issuer-applications/${enc(applicationId)}/submit`),
  walletChallenge: (applicationId: string, walletAddress: string, chainId: string) => apiClient.post<WalletChallenge>(`/issuer-applications/${enc(applicationId)}/wallet-challenge`, { walletAddress, chainId }),
  verifyWallet: (walletId: string, challenge: string, signature: string) => apiClient.post<{ verified: boolean }>(`/issuer-wallets/${enc(walletId)}/verify`, { challenge, signature }),
  adminChainQueue: () => apiClient.get<Record<string, unknown>[]>("/admin/certificate-chain-operations"),
  signingPayload: (operationId: string) => apiClient.get<Record<string, unknown>>(`/certificate-chain-operations/${enc(operationId)}/signing-payload`),
  submitChainOperation: (operationId: string, transactionHash: string, tokenId?: string | number) => apiClient.post(`/certificate-chain-operations/${enc(operationId)}/submit`, { transactionHash, tokenId }),
  confirmChainOperation: (operationId: string) => apiClient.post(`/admin/certificate-chain-operations/${enc(operationId)}/confirm`),
  retryRevertedOperation: (operationId: string) => apiClient.post(`/admin/certificate-chain-operations/${enc(operationId)}/retry-reverted`),
}

export async function connectWallet() {
  if (!window.ethereum) throw new Error(tr("Wallet not available"))
  const accounts = await window.ethereum.request({ method: "eth_requestAccounts" })
  if (!Array.isArray(accounts) || typeof accounts[0] !== "string" || !/^0x[0-9a-f]{40}$/i.test(accounts[0])) throw new Error(tr("Wallet not available"))
  return accounts[0]
}

export async function signOwnership(message: string, address: string) {
  if (!window.ethereum) throw new Error(tr("Wallet not available"))
  const data = "0x" + Array.from(new TextEncoder().encode(message), (byte) => byte.toString(16).padStart(2, "0")).join("")
  const result = await window.ethereum.request({ method: "personal_sign", params: [data, address] })
  if (typeof result !== "string") throw new Error(tr("Wallet signature rejected"))
  return result
}

/** Broadcast only the transaction payload returned by the trusted backend. */
export async function sendIntent(intent: TransactionIntent): Promise<string> {
  if (!window.ethereum) throw new Error(tr("Wallet not available"))
  const accounts = await window.ethereum.request({ method: "eth_requestAccounts" })
  if (!Array.isArray(accounts) || typeof accounts[0] !== "string" || !/^0x[0-9a-f]{40}$/i.test(accounts[0])) {
    throw new Error(tr("Wallet not available"))
  }
  if (accounts[0].toLowerCase() !== intent.walletAddress.toLowerCase() || intent.transaction.from.toLowerCase() !== intent.walletAddress.toLowerCase()) {
    throw new Error(tr("Different wallet selected"))
  }
  const chainHex = (value: string | number) => {
    const parsed = typeof value === "number" ? BigInt(value) : value.startsWith("0x") ? BigInt(value) : BigInt(value)
    if (parsed < 0n) throw new Error(tr("Invalid blockchain network"))
    return `0x${parsed.toString(16)}`
  }
  const requiredChain = chainHex(intent.chainId)
  const txChain = chainHex(intent.transaction.chainId)
  if (txChain !== requiredChain) throw new Error(tr("Transaction network does not match the signing request"))
  const currentChain = await window.ethereum.request({ method: "eth_chainId" })
  if (typeof currentChain !== "string") throw new Error(tr("Could not read wallet chain."))
  if (chainHex(currentChain) !== requiredChain) {
    await window.ethereum.request({ method: "wallet_switchEthereumChain", params: [{ chainId: requiredChain }] })
  }
  const result = await window.ethereum.request({ method: "eth_sendTransaction", params: [intent.transaction] })
  if (typeof result !== "string" || !/^0x[0-9a-f]{64}$/i.test(result)) throw new Error(tr("Wallet did not return a transaction hash"))
  return result
}
