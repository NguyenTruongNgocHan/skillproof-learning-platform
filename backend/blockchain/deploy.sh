#!/usr/bin/env sh
set -eu
: "${BLOCKCHAIN_RPC_URL:?Set RPC URL}"
: "${BLOCKCHAIN_CHAIN_ID:?Set chain ID}"
: "${REGISTRY_DEPLOYER_ACCOUNT:?Set Foundry encrypted keystore account name}"
actual_chain=$(cast chain-id --rpc-url "$BLOCKCHAIN_RPC_URL")
if [ "$actual_chain" != "$BLOCKCHAIN_CHAIN_ID" ]; then echo "RPC chain mismatch" >&2; exit 1; fi
# Foundry prompts for keystore password. No raw private key is passed through backend configuration.
forge create contracts/SkillProofRegistry.sol:SkillProofRegistry --rpc-url "$BLOCKCHAIN_RPC_URL" --account "$REGISTRY_DEPLOYER_ACCOUNT" --broadcast
