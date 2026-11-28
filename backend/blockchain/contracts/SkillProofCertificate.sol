// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;

/// ERC-721 certificate tokens whose ownership is intentionally non-transferable.
/// The organization issuer wallet must be granted issuer role by the owner after deployment.
contract SkillProofCertificate {
    string public name = "SkillProof Certificate";
    string public symbol = "SKCERT";
    address public owner;
    mapping(address => bool) public issuers;
    mapping(uint256 => address) private _owners;
    mapping(address => uint256) private _balances;
    mapping(uint256 => string) private _uris;
    mapping(bytes32 => uint256) public tokenIdByCredential;
    mapping(bytes32 => bool) public revokedCredential;
    mapping(uint256 => bool) public revokedTokenId;

    event Transfer(address indexed from, address indexed to, uint256 indexed tokenId);
    event IssuerUpdated(address indexed issuer, bool enabled);
    event CertificateIssued(uint256 indexed tokenId, address indexed learner, bytes32 indexed credentialKey, bytes32 credentialDigest, string metadataURI);
    event CertificateRevoked(uint256 indexed tokenId, bytes32 indexed credentialKey, string reason);

    modifier onlyOwner() { require(msg.sender == owner, "OWNER_ONLY"); _; }
    modifier onlyIssuer() { require(issuers[msg.sender], "ISSUER_ONLY"); _; }

    constructor() { owner = msg.sender; issuers[msg.sender] = true; emit IssuerUpdated(msg.sender, true); }

    function setIssuer(address issuer, bool enabled) external onlyOwner {
        require(issuer != address(0), "ZERO_ISSUER"); issuers[issuer] = enabled; emit IssuerUpdated(issuer, enabled);
    }
    function supportsInterface(bytes4 interfaceId) external pure returns (bool) {
        return interfaceId == 0x01ffc9a7 || interfaceId == 0x80ac58cd || interfaceId == 0x5b5e139f;
    }
    function balanceOf(address account) external view returns (uint256) { require(account != address(0), "ZERO_ACCOUNT"); return _balances[account]; }
    function ownerOf(uint256 tokenId) public view returns (address) { address tokenOwner = _owners[tokenId]; require(tokenOwner != address(0), "TOKEN_NOT_FOUND"); return tokenOwner; }
    function tokenURI(uint256 tokenId) external view returns (string memory) { ownerOf(tokenId); return _uris[tokenId]; }
    function getApproved(uint256 tokenId) external view returns (address) { ownerOf(tokenId); return address(0); }
    function isApprovedForAll(address, address) external pure returns (bool) { return false; }
    function approve(address, uint256) external pure { revert("SOULBOUND"); }
    function setApprovalForAll(address, bool) external pure { revert("SOULBOUND"); }
    function transferFrom(address, address, uint256) external pure { revert("SOULBOUND"); }
    function safeTransferFrom(address, address, uint256) external pure { revert("SOULBOUND"); }
    function safeTransferFrom(address, address, uint256, bytes calldata) external pure { revert("SOULBOUND"); }

    function issue(address learner, bytes32 credentialKey, bytes32 credentialDigest, string calldata metadataURI) external onlyIssuer returns (uint256 tokenId) {
        require(learner != address(0), "ZERO_LEARNER"); require(credentialKey != bytes32(0), "ZERO_CREDENTIAL_KEY");
        require(bytes(metadataURI).length > 0, "EMPTY_METADATA_URI"); require(!revokedCredential[credentialKey], "CREDENTIAL_REVOKED");
        require(tokenIdByCredential[credentialKey] == 0, "ALREADY_ISSUED");
        tokenId = uint256(credentialKey); require(tokenId != 0 && _owners[tokenId] == address(0), "TOKEN_ID_COLLISION");
        _owners[tokenId] = learner; _balances[learner] += 1; _uris[tokenId] = metadataURI; tokenIdByCredential[credentialKey] = tokenId;
        emit Transfer(address(0), learner, tokenId); emit CertificateIssued(tokenId, learner, credentialKey, credentialDigest, metadataURI);
    }
    function revoke(bytes32 credentialKey, string calldata reason) external onlyIssuer {
        uint256 tokenId = tokenIdByCredential[credentialKey]; require(tokenId != 0, "CERTIFICATE_NOT_ISSUED");
        require(!revokedCredential[credentialKey], "ALREADY_REVOKED"); revokedCredential[credentialKey] = true; revokedTokenId[tokenId] = true;
        emit CertificateRevoked(tokenId, credentialKey, reason);
    }
}
