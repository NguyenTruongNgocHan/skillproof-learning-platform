// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

/// @notice Proof registry. Eligibility is evaluated offchain; authorized organizations sign their own transactions.
contract SkillProofRegistry {
    struct Record { bytes32 digest; bytes32 issuer; uint256 expiresAt; bool revoked; bool exists; }
    address public administrator;
    address public pendingAdministrator;
    mapping(bytes32 => address) public issuerSigner;
    mapping(bytes32 => uint256) public authorizationNonce;
    mapping(bytes32 => Record) private records;
    event IssuerAuthorized(bytes32 indexed issuer, address signer);
    event Issued(bytes32 indexed key, bytes32 indexed issuer, bytes32 digest, uint256 expiresAt);
    event Revoked(bytes32 indexed key);
    event AdministratorProposed(address indexed next);
    event AdministratorAccepted(address indexed next);
    constructor() { administrator = msg.sender; }
    function proposeAdministrator(address next) external { require(msg.sender == administrator && next != address(0), "administrator required"); pendingAdministrator=next; emit AdministratorProposed(next); }
    function acceptAdministrator() external { require(msg.sender==pendingAdministrator,"pending administrator required"); administrator=msg.sender; pendingAdministrator=address(0);emit AdministratorAccepted(msg.sender); }
    /// @dev Zero signer suspends future signing. Expected nonce prevents stale approvals/rotations replay.
    function authorize(bytes32 issuer, address signer, uint256 expectedNonce, uint256 deadline) external {
        require(msg.sender == administrator && issuer != bytes32(0), "administrator required");
        require(block.timestamp <= deadline,"authorization expired");
        require(authorizationNonce[issuer] == expectedNonce, "authorization changed");
        authorizationNonce[issuer] = expectedNonce + 1; issuerSigner[issuer] = signer;
        emit IssuerAuthorized(issuer, signer);
    }
    function issue(bytes32 key, bytes32 digest, bytes32 issuer, uint256 expiresAt, uint256 deadline) external {
        require(issuerSigner[issuer] == msg.sender, "issuer signer required");
        require(block.timestamp <= deadline, "signing intent expired");
        require(!records[key].exists && key != bytes32(0) && digest != bytes32(0), "invalid or duplicate proof");
        records[key] = Record(digest, issuer, expiresAt, false, true); emit Issued(key, issuer, digest, expiresAt);
    }
    function revoke(bytes32 key) external { Record storage r=records[key];require(r.exists && issuerSigner[r.issuer]==msg.sender,"issuer signer required");if(!r.revoked){r.revoked=true;emit Revoked(key);} }
    function proof(bytes32 key) external view returns(bytes32,bytes32,uint256,bool,bool) { Record storage r=records[key];return(r.digest,r.issuer,r.expiresAt,r.revoked,r.exists); }
}
