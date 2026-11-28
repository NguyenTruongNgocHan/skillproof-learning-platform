import { afterEach, describe, it, expect, vi } from "vitest"
import { sendIntent, signOwnership, type TransactionIntent } from "../api/walletApi"
const from = "0x" + "1".repeat(40),
  to = "0x" + "2".repeat(40),
  hash = "0x" + "a".repeat(64)
const intent: TransactionIntent = {
  operationId: "operation",
  walletAddress: from,
  chainId: "0xaa36a7",
  transaction: { from, to, data: "0x1234", value: "0x0", chainId: "0xaa36a7" },
}
afterEach(() => {
  delete window.ethereum
  vi.restoreAllMocks()
})
describe("external organization signer", () => {
  it("rejects an unrelated selected wallet before broadcasting", async () => {
    const request = vi.fn().mockResolvedValue([to])
    window.ethereum = { request }
    await expect(sendIntent(intent)).rejects.toThrow("Different wallet selected")
    expect(request).toHaveBeenCalledTimes(1)
  })
  it("switches chain and broadcasts the server-built transaction unchanged", async () => {
    const request = vi
      .fn()
      .mockResolvedValueOnce([from])
      .mockResolvedValueOnce("0x1")
      .mockResolvedValueOnce(null)
      .mockResolvedValueOnce(hash)
    window.ethereum = { request }
    expect(await sendIntent(intent)).toBe(hash)
    expect(request).toHaveBeenNthCalledWith(3, {
      method: "wallet_switchEthereumChain",
      params: [{ chainId: "0xaa36a7" }],
    })
    expect(request).toHaveBeenLastCalledWith({
      method: "eth_sendTransaction",
      params: [intent.transaction],
    })
  })
  it("signs UTF-8 ownership challenge without requesting private keys", async () => {
    const request = vi.fn().mockResolvedValue("0xsigned")
    window.ethereum = { request }
    await signOwnership("A", from)
    expect(request).toHaveBeenCalledWith({ method: "personal_sign", params: ["0x41", from] })
  })
})
