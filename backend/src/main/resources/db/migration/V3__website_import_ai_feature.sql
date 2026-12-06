-- Reading a company's website to suggest profile values can use AI; such calls are audited like the others.
ALTER TABLE ai_processing_audit DROP CONSTRAINT ai_processing_audit_feature_check;
ALTER TABLE ai_processing_audit ADD CONSTRAINT ai_processing_audit_feature_check
    CHECK (feature IN ('ASSISTANT', 'CLASSIFICATION', 'MATCH_EXPLANATION', 'WEBSITE_IMPORT'));
