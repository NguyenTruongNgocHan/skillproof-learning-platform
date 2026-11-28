package com.skillproof.backend.certification.infrastructure;

import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LearnerWalletRepository {
  private final JdbcTemplate db;
  public LearnerWalletRepository(JdbcTemplate db){this.db=db;}
  public UUID challenge(UUID user,String chain,String address,String hash){return db.queryForObject("insert into learner_wallet_binding(user_id,chain_id,wallet_address,status,challenge_hash,challenge_expires_at) values(?,?,?,'PENDING',?,now()+interval '10 minutes') on conflict(user_id,chain_id) do update set wallet_address=excluded.wallet_address,status='PENDING',challenge_hash=excluded.challenge_hash,challenge_expires_at=excluded.challenge_expires_at,verified_at=null returning id",UUID.class,user,chain,address,hash);}
  public Map<String,Object> binding(UUID id,UUID user){return db.queryForMap("select * from learner_wallet_binding where id=? and user_id=? for update",id,user);}
  public Map<String,Object> verified(UUID user,String chain){return db.queryForMap("select * from learner_wallet_binding where user_id=? and chain_id=? and status='VERIFIED'",user,chain);}
  public void verify(UUID id){db.update("update learner_wallet_binding set status='VERIFIED',verified_at=now(),challenge_hash=null,challenge_expires_at=null where id=?",id);}
}
