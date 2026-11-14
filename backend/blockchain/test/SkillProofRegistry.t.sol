// SPDX-License-Identifier: MIT
pragma solidity ^0.8.24;
import "../contracts/SkillProofRegistry.sol";
interface Vm {function prank(address) external;function expectRevert() external;function warp(uint256) external;}
contract SkillProofRegistryTest {
 Vm constant vm=Vm(address(uint160(uint256(keccak256("hevm cheat code")))));
 SkillProofRegistry registry;bytes32 issuer=keccak256("org");bytes32 key=keccak256("certificate");bytes32 digest=keccak256("credential");address organization=address(0xBEEF);
 function setUp() public {registry=new SkillProofRegistry();registry.authorize(issuer,organization,0,block.timestamp+900);}
 function testOrganizationSignsIssue()public{vm.prank(organization);registry.issue(key,digest,issuer,0,block.timestamp+900);(bytes32 actual,bytes32 owner,,bool revoked,bool exists)=registry.proof(key);require(actual==digest&&owner==issuer&&!revoked&&exists);}
 function testAdministratorCannotIssueForOrganization()public{vm.expectRevert();registry.issue(key,digest,issuer,0,block.timestamp+900);}
 function testDuplicateProofRejected()public{testOrganizationSignsIssue();vm.prank(organization);vm.expectRevert();registry.issue(key,digest,issuer,0,block.timestamp+900);}
 function testOrganizationRevokesWithoutDeletingEvidence()public{testOrganizationSignsIssue();vm.prank(organization);registry.revoke(key);(bytes32 actual,,,bool revoked,bool exists)=registry.proof(key);require(actual==digest&&revoked&&exists);}
 function testRotationRemovesOldSignerAndRejectsStaleNonce()public{registry.authorize(issuer,address(0xCAFE),1,block.timestamp+900);vm.prank(organization);vm.expectRevert();registry.issue(key,digest,issuer,0,block.timestamp+900);vm.expectRevert();registry.authorize(issuer,organization,1,block.timestamp+900);}
 function testExpiredIntentRejected()public{uint256 deadline=block.timestamp+1;vm.warp(block.timestamp+2);vm.prank(organization);vm.expectRevert();registry.issue(key,digest,issuer,0,deadline);}
 function testSuspensionStopsFutureIssuance()public{registry.authorize(issuer,address(0),1,block.timestamp+900);vm.prank(organization);vm.expectRevert();registry.issue(key,digest,issuer,0,block.timestamp+900);}
}
