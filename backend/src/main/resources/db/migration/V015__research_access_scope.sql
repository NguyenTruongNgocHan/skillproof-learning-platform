ALTER TABLE research_data_request ADD COLUMN requested_purpose varchar(80);
ALTER TABLE research_data_request ADD CONSTRAINT ck_research_request_scope
  CHECK((request_type='RESEARCH_ACCESS' AND requested_purpose IS NOT NULL) OR request_type<>'RESEARCH_ACCESS');
CREATE INDEX ix_research_request_scope
  ON research_data_request(requester_user_id,request_type,requested_purpose,status);
