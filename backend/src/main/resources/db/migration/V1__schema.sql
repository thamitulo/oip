-- oip database schema, as of the first release. Add changes as new migrations (V3 onwards).

CREATE TABLE account_tokens (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    purpose character varying(30) NOT NULL,
    token_hash character varying(64) NOT NULL,
    tenant_id uuid,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    created_by uuid,
    CONSTRAINT account_tokens_purpose_check CHECK (((purpose)::text = ANY ((ARRAY['PASSWORD_RESET'::character varying, 'INVITATION'::character varying, 'EMAIL_VERIFICATION'::character varying])::text[])))
);

CREATE TABLE ai_classification_results (
    id uuid NOT NULL,
    opportunity_id uuid NOT NULL,
    model character varying(100) NOT NULL,
    prompt_version character varying(30) NOT NULL,
    result jsonb NOT NULL,
    confidence numeric(4,3),
    overridden_by uuid,
    override_note character varying(1000),
    created_at timestamp with time zone NOT NULL
);

CREATE TABLE ai_processing_audit (
    id uuid NOT NULL,
    tenant_id uuid,
    user_id uuid,
    feature character varying(30) NOT NULL,
    provider character varying(30) NOT NULL,
    model character varying(100) NOT NULL,
    prompt_version character varying(30) NOT NULL,
    status character varying(20) NOT NULL,
    input_tokens bigint,
    output_tokens bigint,
    tool_calls integer DEFAULT 0 NOT NULL,
    latency_ms bigint,
    error character varying(2000),
    subject_id uuid,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT ai_processing_audit_feature_check CHECK (((feature)::text = ANY ((ARRAY['ASSISTANT'::character varying, 'CLASSIFICATION'::character varying, 'MATCH_EXPLANATION'::character varying])::text[]))),
    CONSTRAINT ai_processing_audit_status_check CHECK (((status)::text = ANY ((ARRAY['SUCCEEDED'::character varying, 'FAILED'::character varying, 'REFUSED'::character varying, 'LIMITED'::character varying])::text[])))
);

CREATE TABLE ai_processing_jobs (
    id uuid NOT NULL,
    job_type character varying(30) NOT NULL,
    subject_id uuid NOT NULL,
    status character varying(20) NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    error character varying(2000),
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT ai_processing_jobs_job_type_check CHECK (((job_type)::text = 'CLASSIFY_OPPORTUNITY'::text)),
    CONSTRAINT ai_processing_jobs_status_check CHECK (((status)::text = ANY ((ARRAY['QUEUED'::character varying, 'RUNNING'::character varying, 'SUCCEEDED'::character varying, 'FAILED'::character varying])::text[])))
);

CREATE TABLE assistant_conversations (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    title character varying(200) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

CREATE TABLE assistant_messages (
    id uuid NOT NULL,
    conversation_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    role character varying(20) NOT NULL,
    content text NOT NULL,
    tool_trace jsonb,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT assistant_messages_role_check CHECK (((role)::text = ANY ((ARRAY['USER'::character varying, 'ASSISTANT'::character varying])::text[])))
);

CREATE TABLE audit_events (
    id uuid NOT NULL,
    tenant_id uuid,
    actor_user_id uuid,
    action character varying(100) NOT NULL,
    entity_type character varying(100),
    entity_id character varying(100),
    details jsonb,
    ip_address character varying(64),
    occurred_at timestamp with time zone NOT NULL
);

CREATE TABLE bid_decisions (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    tenant_opportunity_id uuid NOT NULL,
    decision character varying(10) NOT NULL,
    rationale character varying(5000),
    decided_by uuid NOT NULL,
    decided_at timestamp with time zone NOT NULL,
    CONSTRAINT bid_decisions_decision_check CHECK (((decision)::text = ANY ((ARRAY['GO'::character varying, 'NO_GO'::character varying])::text[])))
);

CREATE TABLE bid_documents (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    tenant_opportunity_id uuid NOT NULL,
    file_name character varying(300) NOT NULL,
    content_type character varying(150) NOT NULL,
    size_bytes bigint NOT NULL,
    storage_key character varying(500) NOT NULL,
    checksum_sha256 character varying(64) NOT NULL,
    uploaded_by uuid NOT NULL,
    uploaded_at timestamp with time zone NOT NULL
);

CREATE TABLE bid_pipeline_history (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    tenant_opportunity_id uuid NOT NULL,
    event_type character varying(30) NOT NULL,
    from_value character varying(200),
    to_value character varying(200),
    comment character varying(2000),
    actor_user_id uuid,
    occurred_at timestamp with time zone NOT NULL
);

CREATE TABLE bid_team_members (
    tenant_id uuid NOT NULL,
    tenant_opportunity_id uuid NOT NULL,
    user_id uuid NOT NULL,
    responsibility character varying(200)
);

CREATE TABLE company_capabilities (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    name character varying(200) NOT NULL,
    description text,
    years_experience integer,
    CONSTRAINT company_capabilities_years_experience_check CHECK ((years_experience >= 0))
);

CREATE TABLE company_categories (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    name character varying(200) NOT NULL
);

CREATE TABLE company_certifications (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    name character varying(200) NOT NULL,
    issuing_body character varying(200),
    certificate_number character varying(100),
    valid_until date,
    verification_status character varying(30) DEFAULT 'SELF_DECLARED'::character varying NOT NULL,
    CONSTRAINT company_certifications_verification_status_check CHECK (((verification_status)::text = ANY ((ARRAY['SELF_DECLARED'::character varying, 'DOCUMENT_PROVIDED'::character varying, 'VERIFIED'::character varying, 'EXPIRED'::character varying])::text[])))
);

CREATE TABLE company_commodities (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    name character varying(200) NOT NULL
);

CREATE TABLE company_directors (
    id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    full_name character varying(200) NOT NULL,
    role character varying(20) NOT NULL,
    id_type character varying(20),
    id_number_enc character varying(500),
    id_number_last4 character varying(4),
    income_tax_number character varying(20),
    shareholding_percentage numeric(5,2),
    in_service_of_state boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT company_directors_id_type_check CHECK (((id_type)::text = ANY ((ARRAY['SA_ID'::character varying, 'PASSPORT'::character varying])::text[]))),
    CONSTRAINT company_directors_role_check CHECK (((role)::text = ANY ((ARRAY['DIRECTOR'::character varying, 'MEMBER'::character varying, 'SHAREHOLDER'::character varying, 'TRUSTEE'::character varying])::text[]))),
    CONSTRAINT company_directors_shareholding_percentage_check CHECK (((shareholding_percentage >= (0)::numeric) AND (shareholding_percentage <= (100)::numeric)))
);

CREATE TABLE company_documents (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    document_type character varying(40) NOT NULL,
    file_name character varying(300) NOT NULL,
    content_type character varying(150) NOT NULL,
    size_bytes bigint NOT NULL,
    storage_key character varying(500) NOT NULL,
    checksum_sha256 character varying(64) NOT NULL,
    uploaded_by uuid NOT NULL,
    uploaded_at timestamp with time zone NOT NULL,
    text_content text,
    extraction_status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    description character varying(500),
    CONSTRAINT company_documents_extraction_status_check CHECK (((extraction_status)::text = ANY ((ARRAY['PENDING'::character varying, 'EXTRACTED'::character varying, 'FAILED'::character varying, 'SKIPPED'::character varying])::text[])))
);

CREATE TABLE company_products (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    name character varying(200) NOT NULL
);

CREATE TABLE company_profiles (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    legal_name character varying(300) NOT NULL,
    trading_name character varying(300),
    registration_number character varying(50),
    vat_number character varying(30),
    website character varying(500),
    description text,
    province character varying(40),
    city character varying(120),
    business_size character varying(20),
    annual_turnover_band character varying(40),
    bbbee_level character varying(20),
    black_ownership_percentage numeric(5,2),
    enterprise_classification character varying(20),
    cidb_grading character varying(20),
    mining_sector_experience text,
    government_sector_experience text,
    contact_name character varying(200),
    contact_email character varying(320),
    contact_phone character varying(40),
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    version bigint DEFAULT 0 NOT NULL,
    csd_supplier_number character varying(20),
    income_tax_number character varying(20),
    uif_reference_number character varying(30),
    compensation_fund_number character varying(30),
    cidb_crs_number character varying(30),
    physical_address character varying(500),
    postal_address character varying(500),
    bbbee_certificate_number character varying(100),
    bbbee_certificate_expiry date,
    bbbee_verification_agency character varying(200),
    CONSTRAINT company_profiles_bbbee_level_check CHECK (((bbbee_level)::text = ANY ((ARRAY['LEVEL_1'::character varying, 'LEVEL_2'::character varying, 'LEVEL_3'::character varying, 'LEVEL_4'::character varying, 'LEVEL_5'::character varying, 'LEVEL_6'::character varying, 'LEVEL_7'::character varying, 'LEVEL_8'::character varying, 'NON_COMPLIANT'::character varying, 'UNKNOWN'::character varying])::text[]))),
    CONSTRAINT company_profiles_black_ownership_percentage_check CHECK (((black_ownership_percentage >= (0)::numeric) AND (black_ownership_percentage <= (100)::numeric))),
    CONSTRAINT company_profiles_business_size_check CHECK (((business_size)::text = ANY ((ARRAY['MICRO'::character varying, 'SMALL'::character varying, 'MEDIUM'::character varying, 'LARGE'::character varying])::text[]))),
    CONSTRAINT company_profiles_enterprise_classification_check CHECK (((enterprise_classification)::text = ANY ((ARRAY['EME'::character varying, 'QSE'::character varying, 'GENERIC'::character varying, 'UNKNOWN'::character varying])::text[])))
);

CREATE TABLE company_references (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    client_name character varying(300) NOT NULL,
    project_title character varying(300) NOT NULL,
    description text,
    sector character varying(40),
    contract_value numeric(18,2),
    year_completed integer,
    CONSTRAINT company_references_sector_check CHECK (((sector)::text = ANY ((ARRAY['GOVERNMENT'::character varying, 'MINING'::character varying, 'PRIVATE'::character varying, 'OTHER'::character varying])::text[])))
);

CREATE TABLE company_regions (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    name character varying(200) NOT NULL
);

CREATE TABLE company_registrations (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    registration_type character varying(40) NOT NULL,
    registration_body character varying(200) NOT NULL,
    registration_number character varying(100),
    valid_until date,
    verification_status character varying(30) DEFAULT 'SELF_DECLARED'::character varying NOT NULL,
    CONSTRAINT company_registrations_registration_type_check CHECK (((registration_type)::text = ANY ((ARRAY['CSD'::character varying, 'CIDB'::character varying, 'SUPPLIER_PORTAL'::character varying, 'PROFESSIONAL_BODY'::character varying, 'TAX'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT company_registrations_verification_status_check CHECK (((verification_status)::text = ANY ((ARRAY['SELF_DECLARED'::character varying, 'DOCUMENT_PROVIDED'::character varying, 'VERIFIED'::character varying, 'EXPIRED'::character varying])::text[])))
);

CREATE TABLE company_services (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    company_profile_id uuid NOT NULL,
    name character varying(200) NOT NULL
);

CREATE TABLE crawl_errors (
    id uuid NOT NULL,
    run_id uuid NOT NULL,
    source_id uuid NOT NULL,
    error_type character varying(40) NOT NULL,
    message text NOT NULL,
    url character varying(2000),
    item_reference character varying(500),
    occurred_at timestamp with time zone NOT NULL
);

CREATE TABLE crawl_job_runs (
    id uuid NOT NULL,
    job_id uuid NOT NULL,
    source_id uuid NOT NULL,
    attempt integer DEFAULT 1 NOT NULL,
    started_at timestamp with time zone NOT NULL,
    finished_at timestamp with time zone,
    status character varying(20) NOT NULL,
    outcome character varying(40),
    records_found integer DEFAULT 0 NOT NULL,
    records_discovered integer DEFAULT 0 NOT NULL,
    records_updated integer DEFAULT 0 NOT NULL,
    records_unchanged integer DEFAULT 0 NOT NULL,
    records_rejected integer DEFAULT 0 NOT NULL,
    http_status integer,
    content_hash character varying(64),
    message text,
    execution_log text,
    CONSTRAINT crawl_job_runs_outcome_check CHECK (((outcome)::text = ANY ((ARRAY['SUCCESS'::character varying, 'SUCCESS_ZERO_RESULTS'::character varying, 'NO_CHANGE'::character varying, 'CRAWL_FAILED'::character varying, 'SOURCE_UNAVAILABLE'::character varying, 'AUTHENTICATION_REQUIRED'::character varying, 'ACCESS_DENIED'::character varying, 'RATE_LIMITED'::character varying, 'PARSER_FAILED'::character varying, 'BLOCKED_BY_ROBOTS'::character varying, 'NOT_PERMITTED'::character varying])::text[]))),
    CONSTRAINT crawl_job_runs_status_check CHECK (((status)::text = ANY ((ARRAY['RUNNING'::character varying, 'SUCCEEDED'::character varying, 'FAILED'::character varying])::text[])))
);

CREATE TABLE crawl_jobs (
    id uuid NOT NULL,
    source_id uuid NOT NULL,
    trigger_type character varying(20) NOT NULL,
    requested_by uuid,
    requested_at timestamp with time zone NOT NULL,
    status character varying(20) NOT NULL,
    completed_at timestamp with time zone,
    skip_reason character varying(500),
    CONSTRAINT crawl_jobs_status_check CHECK (((status)::text = ANY ((ARRAY['QUEUED'::character varying, 'RUNNING'::character varying, 'COMPLETED'::character varying, 'SKIPPED'::character varying])::text[]))),
    CONSTRAINT crawl_jobs_trigger_type_check CHECK (((trigger_type)::text = ANY ((ARRAY['SCHEDULED'::character varying, 'MANUAL'::character varying])::text[])))
);

CREATE TABLE crawl_schedules (
    id uuid NOT NULL,
    source_id uuid NOT NULL,
    interval_minutes integer DEFAULT 1440 NOT NULL,
    next_run_at timestamp with time zone,
    consecutive_failures integer DEFAULT 0 NOT NULL,
    backoff_until timestamp with time zone,
    lease_owner character varying(100),
    lease_until timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT crawl_schedules_interval_minutes_check CHECK ((interval_minutes >= 15))
);

CREATE TABLE focus_areas (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    name character varying(120) NOT NULL,
    description character varying(1000),
    template_code character varying(40),
    keywords character varying(2000),
    event_types character varying(500),
    provinces character varying(500),
    sectors character varying(200),
    include_closed boolean DEFAULT false NOT NULL,
    notify boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    search_documents boolean DEFAULT false NOT NULL,
    exclude_keywords character varying(2000)
);

CREATE TABLE form_fills (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    tenant_opportunity_id uuid NOT NULL,
    source_document_id uuid,
    storage_key character varying(500) NOT NULL,
    file_name character varying(300) NOT NULL,
    page_count integer NOT NULL,
    status character varying(20) NOT NULL,
    placements jsonb DEFAULT '[]'::jsonb NOT NULL,
    ocr_pages integer DEFAULT 0 NOT NULL,
    warnings jsonb DEFAULT '[]'::jsonb NOT NULL,
    bid_document_id uuid,
    created_by uuid NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT form_fills_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'GENERATED'::character varying])::text[])))
);

CREATE TABLE mining_companies (
    id uuid NOT NULL,
    organisation_id uuid NOT NULL,
    primary_commodities character varying(500),
    notes text,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

CREATE TABLE mining_operations (
    id uuid NOT NULL,
    mining_company_id uuid NOT NULL,
    name character varying(200) NOT NULL,
    province character varying(40),
    locality character varying(200),
    commodity character varying(200),
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

CREATE TABLE notification_deliveries (
    id uuid NOT NULL,
    notification_id uuid NOT NULL,
    channel character varying(20) NOT NULL,
    status character varying(20) NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    sent_at timestamp with time zone,
    error character varying(1000),
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT notification_deliveries_channel_check CHECK (((channel)::text = ANY ((ARRAY['EMAIL'::character varying, 'SMS'::character varying, 'WHATSAPP'::character varying])::text[]))),
    CONSTRAINT notification_deliveries_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'SENT'::character varying, 'FAILED'::character varying, 'SKIPPED'::character varying])::text[])))
);

CREATE TABLE notification_preferences (
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    in_app_enabled boolean DEFAULT true NOT NULL,
    email_enabled boolean DEFAULT true NOT NULL,
    email_frequency character varying(20) DEFAULT 'DAILY_DIGEST'::character varying NOT NULL,
    min_match_score integer DEFAULT 60 NOT NULL,
    urgent_alerts boolean DEFAULT true NOT NULL,
    closing_reminder_days integer DEFAULT 3 NOT NULL,
    provinces character varying(500),
    event_types character varying(500),
    sectors character varying(200),
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT notification_preferences_closing_reminder_days_check CHECK (((closing_reminder_days >= 0) AND (closing_reminder_days <= 30))),
    CONSTRAINT notification_preferences_email_frequency_check CHECK (((email_frequency)::text = ANY ((ARRAY['IMMEDIATE'::character varying, 'DAILY_DIGEST'::character varying, 'OFF'::character varying])::text[]))),
    CONSTRAINT notification_preferences_min_match_score_check CHECK (((min_match_score >= 0) AND (min_match_score <= 100)))
);

CREATE TABLE notifications (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    type character varying(40) NOT NULL,
    title character varying(300) NOT NULL,
    body character varying(2000),
    link character varying(500),
    opportunity_id uuid,
    dedup_key character varying(300) NOT NULL,
    read_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT notifications_type_check CHECK (((type)::text = ANY ((ARRAY['NEW_MATCH'::character varying, 'CLOSING_SOON'::character varying, 'CLOSING_DATE_CHANGED'::character varying, 'NEW_DOCUMENT'::character varying, 'STATUS_CHANGED'::character varying, 'OPPORTUNITY_CHANGED'::character varying, 'ASSIGNED'::character varying, 'TASK_DUE'::character varying, 'SOURCE_FAILURE'::character varying, 'FOCUS_MATCH'::character varying])::text[])))
);

CREATE TABLE opportunities (
    id uuid NOT NULL,
    source_id uuid NOT NULL,
    organisation_id uuid,
    source_reference character varying(500) NOT NULL,
    reference_number character varying(300),
    title character varying(1000) NOT NULL,
    description text,
    event_type character varying(40) NOT NULL,
    procurement_category character varying(40) DEFAULT 'NOT_SPECIFIED'::character varying NOT NULL,
    source_category_label character varying(300),
    status character varying(20) NOT NULL,
    status_inferred boolean DEFAULT false NOT NULL,
    province character varying(40),
    locality character varying(300),
    mine_site character varying(300),
    published_at timestamp with time zone,
    closing_at timestamp with time zone,
    closing_date date,
    closing_time_specified boolean DEFAULT false NOT NULL,
    closing_raw character varying(200),
    estimated_value numeric(20,2),
    currency character varying(3),
    contract_duration character varying(300),
    briefing_details text,
    briefing_compulsory boolean,
    contact_name character varying(300),
    contact_email character varying(320),
    contact_phone character varying(100),
    source_url character varying(2000) NOT NULL,
    evidence_url character varying(2000),
    content_hash character varying(64) NOT NULL,
    duplicate_of_id uuid,
    first_discovered_at timestamp with time zone NOT NULL,
    last_seen_at timestamp with time zone NOT NULL,
    last_checked_at timestamp with time zone NOT NULL,
    last_changed_at timestamp with time zone,
    last_run_id uuid,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    search_vector tsvector GENERATED ALWAYS AS (((((setweight(to_tsvector('english'::regconfig, (COALESCE(reference_number, ''::character varying))::text), 'A'::"char") || setweight(to_tsvector('english'::regconfig, (COALESCE(title, ''::character varying))::text), 'A'::"char")) || setweight(to_tsvector('english'::regconfig, (COALESCE(source_category_label, ''::character varying))::text), 'B'::"char")) || setweight(to_tsvector('english'::regconfig, (COALESCE(locality, ''::character varying))::text), 'C'::"char")) || setweight(to_tsvector('english'::regconfig, COALESCE(description, ''::text)), 'C'::"char"))) STORED,
    submission_method character varying(30) DEFAULT 'NOT_SPECIFIED'::character varying NOT NULL,
    submission_channel character varying(300),
    submission_address character varying(1000),
    submission_provenance character varying(20),
    submission_evidence character varying(2000),
    two_envelope boolean,
    briefing_at timestamp with time zone,
    briefing_venue character varying(1000),
    special_conditions text,
    mining_related boolean DEFAULT false NOT NULL,
    mining_evidence character varying(500),
    closing_provenance character varying(20),
    title_vector tsvector GENERATED ALWAYS AS (to_tsvector('english'::regconfig, (((COALESCE(reference_number, ''::character varying))::text || ' '::text) || (COALESCE(title, ''::character varying))::text))) STORED,
    CONSTRAINT opportunities_closing_provenance_check CHECK (((closing_provenance)::text = ANY ((ARRAY['SOURCE'::character varying, 'SOURCE_POLICY'::character varying, 'DOCUMENT'::character varying, 'AI'::character varying, 'HUMAN'::character varying])::text[]))),
    CONSTRAINT opportunities_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'CLOSED'::character varying, 'AWARDED'::character varying, 'CANCELLED'::character varying, 'EXPIRED'::character varying, 'UNKNOWN'::character varying])::text[]))),
    CONSTRAINT opportunities_submission_method_check CHECK (((submission_method)::text = ANY ((ARRAY['ELECTRONIC'::character varying, 'PHYSICAL'::character varying, 'ELECTRONIC_OR_PHYSICAL'::character varying, 'NOT_SPECIFIED'::character varying])::text[]))),
    CONSTRAINT opportunities_submission_provenance_check CHECK (((submission_provenance)::text = ANY ((ARRAY['SOURCE'::character varying, 'SOURCE_POLICY'::character varying, 'DOCUMENT'::character varying, 'AI'::character varying, 'HUMAN'::character varying])::text[])))
);

CREATE TABLE opportunity_categories (
    id uuid NOT NULL,
    opportunity_id uuid NOT NULL,
    category_type character varying(40) NOT NULL,
    code character varying(200) NOT NULL,
    provenance character varying(20) NOT NULL,
    confidence numeric(4,3),
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT opportunity_categories_category_type_check CHECK (((category_type)::text = ANY ((ARRAY['PROCUREMENT_CATEGORY'::character varying, 'INDUSTRY'::character varying, 'COMMODITY'::character varying, 'SERVICE'::character varying, 'PRODUCT'::character varying])::text[]))),
    CONSTRAINT opportunity_categories_provenance_check CHECK (((provenance)::text = ANY ((ARRAY['SOURCE'::character varying, 'RULE'::character varying, 'AI'::character varying, 'HUMAN'::character varying])::text[])))
);

CREATE TABLE opportunity_documents (
    id uuid NOT NULL,
    opportunity_id uuid NOT NULL,
    title character varying(1000),
    url character varying(2000) NOT NULL,
    document_type character varying(40) DEFAULT 'OTHER'::character varying NOT NULL,
    file_format character varying(20),
    published_at timestamp with time zone,
    first_seen_at timestamp with time zone NOT NULL,
    last_seen_at timestamp with time zone NOT NULL,
    removed_at timestamp with time zone
);

CREATE TABLE opportunity_matches (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    opportunity_id uuid NOT NULL,
    score integer NOT NULL,
    label character varying(30) NOT NULL,
    dimension_scores jsonb NOT NULL,
    matched jsonb NOT NULL,
    missing jsonb NOT NULL,
    disqualifiers jsonb NOT NULL,
    ai_explanation jsonb,
    profile_version bigint NOT NULL,
    opportunity_hash character varying(64) NOT NULL,
    computed_at timestamp with time zone NOT NULL,
    CONSTRAINT opportunity_matches_label_check CHECK (((label)::text = ANY ((ARRAY['STRONG_MATCH'::character varying, 'POSSIBLE_MATCH'::character varying, 'WEAK_MATCH'::character varying, 'REQUIRES_MANUAL_REVIEW'::character varying])::text[]))),
    CONSTRAINT opportunity_matches_score_check CHECK (((score >= 0) AND (score <= 100)))
);

CREATE TABLE opportunity_notes (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    tenant_opportunity_id uuid NOT NULL,
    author_id uuid NOT NULL,
    body character varying(10000) NOT NULL,
    created_at timestamp with time zone NOT NULL
);

CREATE TABLE opportunity_requirements (
    id uuid NOT NULL,
    opportunity_id uuid NOT NULL,
    requirement_type character varying(40) NOT NULL,
    value character varying(500),
    mandatory boolean,
    provenance character varying(20) NOT NULL,
    confidence numeric(4,3),
    evidence character varying(2000),
    source_document_id uuid,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT opportunity_requirements_provenance_check CHECK (((provenance)::text = ANY ((ARRAY['SOURCE'::character varying, 'SOURCE_POLICY'::character varying, 'DOCUMENT'::character varying, 'AI'::character varying, 'HUMAN'::character varying])::text[]))),
    CONSTRAINT opportunity_requirements_requirement_type_check CHECK (((requirement_type)::text = ANY ((ARRAY['CIDB_GRADING'::character varying, 'BBBEE_LEVEL'::character varying, 'PREFERENCE_POINT_SYSTEM'::character varying, 'CSD_REGISTRATION'::character varying, 'TAX_COMPLIANCE'::character varying, 'PROFESSIONAL_REGISTRATION'::character varying, 'CERTIFICATION'::character varying, 'COMPULSORY_BRIEFING'::character varying, 'LOCAL_CONTENT'::character varying, 'EXPERIENCE'::character varying, 'GEOGRAPHIC_RESTRICTION'::character varying, 'OTHER'::character varying])::text[])))
);

CREATE TABLE opportunity_tasks (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    tenant_opportunity_id uuid NOT NULL,
    title character varying(300) NOT NULL,
    due_at timestamp with time zone,
    assignee_id uuid,
    status character varying(20) DEFAULT 'OPEN'::character varying NOT NULL,
    remind_at timestamp with time zone,
    reminder_sent_at timestamp with time zone,
    created_by uuid NOT NULL,
    created_at timestamp with time zone NOT NULL,
    completed_at timestamp with time zone,
    CONSTRAINT opportunity_tasks_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'DONE'::character varying, 'CANCELLED'::character varying])::text[])))
);

CREATE TABLE permissions (
    code character varying(80) NOT NULL,
    description character varying(255) NOT NULL
);

CREATE TABLE procurement_channels (
    id uuid NOT NULL,
    organisation_id uuid NOT NULL,
    channel_type character varying(40) NOT NULL,
    name character varying(200) NOT NULL,
    url character varying(1000),
    supplier_platform_id uuid,
    description text,
    verification_status character varying(30) DEFAULT 'PENDING_VERIFICATION'::character varying NOT NULL,
    last_verified_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT procurement_channels_channel_type_check CHECK (((channel_type)::text = ANY ((ARRAY['PUBLIC_TENDER_LISTING'::character varying, 'EOI_ESD_PAGE'::character varying, 'SUPPLIER_REGISTRATION'::character varying, 'SUPPLIER_PLATFORM'::character varying, 'LOGIN_RFQ_SYSTEM'::character varying, 'PROCUREMENT_CONTACT'::character varying, 'PUBLIC_API'::character varying, 'NO_PUBLIC_FEED_FOUND'::character varying])::text[]))),
    CONSTRAINT procurement_channels_verification_status_check CHECK (((verification_status)::text = ANY ((ARRAY['PENDING_VERIFICATION'::character varying, 'VERIFIED'::character varying, 'UNREACHABLE'::character varying, 'BLOCKED'::character varying])::text[])))
);

CREATE TABLE procurement_contacts (
    id uuid NOT NULL,
    organisation_id uuid NOT NULL,
    name character varying(200),
    role_title character varying(200),
    email character varying(320),
    phone character varying(40),
    source_url character varying(1000),
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

CREATE TABLE procurement_organisations (
    id uuid NOT NULL,
    name character varying(300) NOT NULL,
    short_name character varying(100),
    organisation_type character varying(40) NOT NULL,
    sector character varying(20) NOT NULL,
    website character varying(500),
    website_verification character varying(30) DEFAULT 'UNVERIFIED'::character varying NOT NULL,
    website_verified_at timestamp with time zone,
    province character varying(40),
    country character varying(2) DEFAULT 'ZA'::character varying NOT NULL,
    external_source character varying(50),
    external_id character varying(100),
    notes text,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT procurement_organisations_organisation_type_check CHECK (((organisation_type)::text = ANY ((ARRAY['NATIONAL_DEPARTMENT'::character varying, 'PROVINCIAL_DEPARTMENT'::character varying, 'MUNICIPALITY'::character varying, 'MUNICIPAL_ENTITY'::character varying, 'PUBLIC_ENTITY'::character varying, 'STATE_OWNED_COMPANY'::character varying, 'EDUCATIONAL_INSTITUTION'::character varying, 'WATER_BOARD'::character varying, 'ENERGY_ENTITY'::character varying, 'TRANSPORT_ENTITY'::character varying, 'HEALTHCARE_INSTITUTION'::character varying, 'MINING_COMPANY'::character varying, 'PRIVATE_COMPANY'::character varying, 'AGGREGATOR'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT procurement_organisations_sector_check CHECK (((sector)::text = ANY ((ARRAY['GOVERNMENT'::character varying, 'MINING'::character varying, 'PRIVATE'::character varying, 'AGGREGATOR'::character varying])::text[]))),
    CONSTRAINT procurement_organisations_website_verification_check CHECK (((website_verification)::text = ANY ((ARRAY['UNVERIFIED'::character varying, 'VERIFIED'::character varying, 'UNREACHABLE'::character varying, 'BLOCKED'::character varying])::text[])))
);

CREATE TABLE rate_limit_counters (
    limiter_key character varying(200) NOT NULL,
    window_start timestamp with time zone NOT NULL,
    hits integer NOT NULL
);

CREATE TABLE reference_codes (
    code_type character varying(40) NOT NULL,
    code character varying(80) NOT NULL,
    label character varying(200) NOT NULL,
    description character varying(500),
    sort_order integer DEFAULT 0 NOT NULL
);

CREATE TABLE role_permissions (
    role_code character varying(40) NOT NULL,
    permission_code character varying(80) NOT NULL
);

CREATE TABLE roles (
    code character varying(40) NOT NULL,
    scope character varying(20) NOT NULL,
    description character varying(255) NOT NULL,
    rank integer NOT NULL,
    CONSTRAINT roles_scope_check CHECK (((scope)::text = ANY ((ARRAY['PLATFORM'::character varying, 'TENANT'::character varying])::text[])))
);

CREATE TABLE source_adapters (
    code character varying(40) NOT NULL,
    name character varying(200) NOT NULL,
    description character varying(1000) NOT NULL,
    implemented boolean DEFAULT false NOT NULL
);

CREATE TABLE source_change_events (
    id uuid NOT NULL,
    opportunity_id uuid NOT NULL,
    source_id uuid NOT NULL,
    run_id uuid,
    field_name character varying(100) NOT NULL,
    old_value text,
    new_value text,
    material boolean NOT NULL,
    detected_at timestamp with time zone NOT NULL
);

CREATE TABLE source_documents (
    id uuid NOT NULL,
    opportunity_document_id uuid NOT NULL,
    opportunity_id uuid NOT NULL,
    status character varying(20) NOT NULL,
    content_type character varying(200),
    size_bytes bigint,
    checksum_sha256 character varying(64),
    storage_key character varying(500),
    page_count integer,
    text_content text,
    text_truncated boolean DEFAULT false NOT NULL,
    error character varying(2000),
    attempts integer DEFAULT 0 NOT NULL,
    next_attempt_at timestamp with time zone,
    downloaded_at timestamp with time zone,
    extracted_at timestamp with time zone,
    original_deleted_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    text_vector tsvector GENERATED ALWAYS AS (to_tsvector('english'::regconfig, "left"(COALESCE(text_content, ''::text), 500000))) STORED,
    CONSTRAINT source_documents_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'EXTRACTED'::character varying, 'FAILED'::character varying, 'SKIPPED'::character varying])::text[])))
);

CREATE TABLE source_observations (
    id uuid NOT NULL,
    source_id uuid NOT NULL,
    run_id uuid,
    url character varying(2000) NOT NULL,
    http_status integer,
    content_type character varying(200),
    content_hash character varying(64),
    bytes bigint,
    fetched_at timestamp with time zone NOT NULL,
    excerpt text
);

CREATE TABLE source_registry (
    id uuid NOT NULL,
    name character varying(300) NOT NULL,
    organisation_id uuid,
    source_url character varying(1000),
    source_type character varying(40) NOT NULL,
    sector character varying(20) NOT NULL,
    country character varying(2) DEFAULT 'ZA'::character varying NOT NULL,
    industry character varying(100),
    access_method character varying(30) NOT NULL,
    integration_status character varying(30) NOT NULL,
    enabled boolean DEFAULT false NOT NULL,
    authentication_required boolean,
    publicly_accessible boolean,
    robots_policy character varying(20) DEFAULT 'UNKNOWN'::character varying NOT NULL,
    terms_review_status character varying(20) DEFAULT 'NOT_REVIEWED'::character varying NOT NULL,
    licence_notes text,
    rate_limit_per_minute integer DEFAULT 6 NOT NULL,
    adapter_type character varying(40),
    parser_config jsonb,
    reliability character varying(20) DEFAULT 'UNKNOWN'::character varying NOT NULL,
    priority integer DEFAULT 100 NOT NULL,
    verification_notes text,
    last_verified_at timestamp with time zone,
    last_attempted_crawl_at timestamp with time zone,
    last_successful_crawl_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT ck_source_enabled_requires_permitted_access CHECK (((NOT enabled) OR (((integration_status)::text = ANY ((ARRAY['ACTIVE_PUBLIC'::character varying, 'ACTIVE_API'::character varying, 'AUTHORISED_INTEGRATION'::character varying])::text[])) AND ((terms_review_status)::text <> 'PROHIBITED'::text) AND ((robots_policy)::text <> 'DISALLOWED'::text) AND (adapter_type IS NOT NULL) AND (source_url IS NOT NULL)))),
    CONSTRAINT source_registry_access_method_check CHECK (((access_method)::text = ANY ((ARRAY['PUBLIC_HTML'::character varying, 'PUBLIC_API'::character varying, 'RSS'::character varying, 'JS_RENDERED'::character varying, 'DOCUMENT_DOWNLOAD'::character varying, 'CSV_EXCEL'::character varying, 'LOGIN_REQUIRED'::character varying, 'REGISTRATION_REQUIRED'::character varying, 'LICENSED_FEED'::character varying, 'MANUAL'::character varying, 'UNKNOWN'::character varying])::text[]))),
    CONSTRAINT source_registry_integration_status_check CHECK (((integration_status)::text = ANY ((ARRAY['ACTIVE_PUBLIC'::character varying, 'ACTIVE_API'::character varying, 'AUTHORISED_INTEGRATION'::character varying, 'LOGIN_REQUIRED'::character varying, 'REGISTRATION_REQUIRED'::character varying, 'PENDING_VERIFICATION'::character varying, 'TEMPORARILY_UNAVAILABLE'::character varying, 'DISABLED'::character varying, 'UNSUPPORTED'::character varying])::text[]))),
    CONSTRAINT source_registry_rate_limit_per_minute_check CHECK (((rate_limit_per_minute >= 1) AND (rate_limit_per_minute <= 120))),
    CONSTRAINT source_registry_reliability_check CHECK (((reliability)::text = ANY ((ARRAY['UNKNOWN'::character varying, 'LOW'::character varying, 'MEDIUM'::character varying, 'HIGH'::character varying])::text[]))),
    CONSTRAINT source_registry_robots_policy_check CHECK (((robots_policy)::text = ANY ((ARRAY['UNKNOWN'::character varying, 'ALLOWED'::character varying, 'DISALLOWED'::character varying, 'NOT_PRESENT'::character varying])::text[]))),
    CONSTRAINT source_registry_sector_check CHECK (((sector)::text = ANY ((ARRAY['GOVERNMENT'::character varying, 'MINING'::character varying, 'PRIVATE'::character varying, 'AGGREGATOR'::character varying])::text[]))),
    CONSTRAINT source_registry_source_type_check CHECK (((source_type)::text = ANY ((ARRAY['TENDER_LISTING'::character varying, 'ESD_PORTAL'::character varying, 'SUPPLIER_PORTAL'::character varying, 'PROCUREMENT_PAGE'::character varying, 'API'::character varying, 'RSS_FEED'::character varying, 'DOCUMENT_LISTING'::character varying, 'AGGREGATOR'::character varying, 'COMPANY_WEBSITE'::character varying])::text[]))),
    CONSTRAINT source_registry_terms_review_status_check CHECK (((terms_review_status)::text = ANY ((ARRAY['NOT_REVIEWED'::character varying, 'APPROVED'::character varying, 'RESTRICTED'::character varying, 'PROHIBITED'::character varying])::text[])))
);

CREATE TABLE subscription_plans (
    id uuid NOT NULL,
    code character varying(40) NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(500),
    max_users integer,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

CREATE TABLE supplier_platforms (
    id uuid NOT NULL,
    name character varying(200) NOT NULL,
    platform_type character varying(40) NOT NULL,
    website character varying(500),
    access_notes text,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT supplier_platforms_platform_type_check CHECK (((platform_type)::text = ANY ((ARRAY['GOVERNMENT_REGISTRY'::character varying, 'GOVERNMENT_PORTAL'::character varying, 'SAP_ARIBA'::character varying, 'COUPA'::character varying, 'B1SA'::character varying, 'SALESFORCE_PORTAL'::character varying, 'FABRIC_WORKFLOWS'::character varying, 'DYNAMICS_365'::character varying, 'CUSTOM_PORTAL'::character varying, 'OTHER'::character varying])::text[])))
);

CREATE TABLE system_settings (
    setting_key character varying(100) NOT NULL,
    setting_value text NOT NULL,
    description character varying(500),
    updated_at timestamp with time zone NOT NULL,
    updated_by uuid
);

CREATE TABLE tenant_match_settings (
    tenant_id uuid NOT NULL,
    weight_services integer DEFAULT 30 NOT NULL,
    weight_industry integer DEFAULT 20 NOT NULL,
    weight_capability integer DEFAULT 20 NOT NULL,
    weight_geography integer DEFAULT 10 NOT NULL,
    weight_registrations integer DEFAULT 10 NOT NULL,
    weight_other integer DEFAULT 10 NOT NULL,
    strong_threshold integer DEFAULT 70 NOT NULL,
    possible_threshold integer DEFAULT 45 NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT ck_weights CHECK (((((((weight_services + weight_industry) + weight_capability) + weight_geography) + weight_registrations) + weight_other) = 100))
);

CREATE TABLE tenant_opportunities (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    opportunity_id uuid NOT NULL,
    stage character varying(40) NOT NULL,
    priority character varying(10) DEFAULT 'MEDIUM'::character varying NOT NULL,
    assigned_to uuid,
    submitted_at timestamp with time zone,
    outcome_notes text,
    bid_value numeric(20,2),
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT tenant_opportunities_priority_check CHECK (((priority)::text = ANY ((ARRAY['LOW'::character varying, 'MEDIUM'::character varying, 'HIGH'::character varying])::text[]))),
    CONSTRAINT tenant_opportunities_stage_check CHECK (((stage)::text = ANY ((ARRAY['DISCOVERED'::character varying, 'UNDER_REVIEW'::character varying, 'SHORTLISTED'::character varying, 'GO_NO_GO'::character varying, 'DOCUMENTS_BEING_PREPARED'::character varying, 'BID_IN_PROGRESS'::character varying, 'SUBMITTED'::character varying, 'AWARDED'::character varying, 'UNSUCCESSFUL'::character varying, 'WITHDRAWN'::character varying, 'EXPIRED'::character varying])::text[])))
);

CREATE TABLE tenant_subscriptions (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    plan_id uuid NOT NULL,
    status character varying(20) NOT NULL,
    started_at timestamp with time zone NOT NULL,
    ends_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT tenant_subscriptions_status_check CHECK (((status)::text = ANY ((ARRAY['TRIAL'::character varying, 'ACTIVE'::character varying, 'PAST_DUE'::character varying, 'CANCELLED'::character varying])::text[])))
);

CREATE TABLE tenant_users (
    id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    role_code character varying(40) NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT tenant_users_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'DISABLED'::character varying])::text[])))
);

CREATE TABLE tenants (
    id uuid NOT NULL,
    name character varying(200) NOT NULL,
    slug character varying(100) NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    timezone character varying(64) DEFAULT 'Africa/Johannesburg'::character varying NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT tenants_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'SUSPENDED'::character varying, 'CLOSED'::character varying])::text[])))
);

CREATE TABLE user_sessions (
    id uuid NOT NULL,
    user_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    refresh_token_hash character varying(64) NOT NULL,
    user_agent character varying(500),
    ip_address character varying(64),
    created_at timestamp with time zone NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    revoked_at timestamp with time zone,
    replaced_by uuid
);

CREATE TABLE users (
    id uuid NOT NULL,
    email character varying(320) NOT NULL,
    password_hash character varying(255) NOT NULL,
    full_name character varying(200) NOT NULL,
    timezone character varying(64) DEFAULT 'Africa/Johannesburg'::character varying NOT NULL,
    platform_admin boolean DEFAULT false NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    terms_accepted_at timestamp with time zone,
    marketing_consent boolean DEFAULT false NOT NULL,
    marketing_consent_at timestamp with time zone,
    last_login_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by uuid,
    updated_by uuid,
    version bigint DEFAULT 0 NOT NULL,
    deleted_at timestamp with time zone,
    email_verified_at timestamp with time zone,
    CONSTRAINT users_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'DISABLED'::character varying, 'INVITED'::character varying])::text[])))
);

ALTER TABLE ONLY account_tokens
    ADD CONSTRAINT account_tokens_pkey PRIMARY KEY (id);

ALTER TABLE ONLY ai_classification_results
    ADD CONSTRAINT ai_classification_results_pkey PRIMARY KEY (id);

ALTER TABLE ONLY ai_processing_audit
    ADD CONSTRAINT ai_processing_audit_pkey PRIMARY KEY (id);

ALTER TABLE ONLY ai_processing_jobs
    ADD CONSTRAINT ai_processing_jobs_pkey PRIMARY KEY (id);

ALTER TABLE ONLY assistant_conversations
    ADD CONSTRAINT assistant_conversations_pkey PRIMARY KEY (id);

ALTER TABLE ONLY assistant_messages
    ADD CONSTRAINT assistant_messages_pkey PRIMARY KEY (id);

ALTER TABLE ONLY audit_events
    ADD CONSTRAINT audit_events_pkey PRIMARY KEY (id);

ALTER TABLE ONLY bid_decisions
    ADD CONSTRAINT bid_decisions_pkey PRIMARY KEY (id);

ALTER TABLE ONLY bid_documents
    ADD CONSTRAINT bid_documents_pkey PRIMARY KEY (id);

ALTER TABLE ONLY bid_pipeline_history
    ADD CONSTRAINT bid_pipeline_history_pkey PRIMARY KEY (id);

ALTER TABLE ONLY bid_team_members
    ADD CONSTRAINT bid_team_members_pkey PRIMARY KEY (tenant_opportunity_id, user_id);

ALTER TABLE ONLY company_capabilities
    ADD CONSTRAINT company_capabilities_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_categories
    ADD CONSTRAINT company_categories_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_certifications
    ADD CONSTRAINT company_certifications_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_commodities
    ADD CONSTRAINT company_commodities_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_directors
    ADD CONSTRAINT company_directors_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_documents
    ADD CONSTRAINT company_documents_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_products
    ADD CONSTRAINT company_products_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_profiles
    ADD CONSTRAINT company_profiles_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_profiles
    ADD CONSTRAINT company_profiles_tenant_id_key UNIQUE (tenant_id);

ALTER TABLE ONLY company_references
    ADD CONSTRAINT company_references_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_regions
    ADD CONSTRAINT company_regions_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_registrations
    ADD CONSTRAINT company_registrations_pkey PRIMARY KEY (id);

ALTER TABLE ONLY company_services
    ADD CONSTRAINT company_services_pkey PRIMARY KEY (id);

ALTER TABLE ONLY crawl_errors
    ADD CONSTRAINT crawl_errors_pkey PRIMARY KEY (id);

ALTER TABLE ONLY crawl_job_runs
    ADD CONSTRAINT crawl_job_runs_pkey PRIMARY KEY (id);

ALTER TABLE ONLY crawl_jobs
    ADD CONSTRAINT crawl_jobs_pkey PRIMARY KEY (id);

ALTER TABLE ONLY crawl_schedules
    ADD CONSTRAINT crawl_schedules_pkey PRIMARY KEY (id);

ALTER TABLE ONLY crawl_schedules
    ADD CONSTRAINT crawl_schedules_source_id_key UNIQUE (source_id);

ALTER TABLE ONLY focus_areas
    ADD CONSTRAINT focus_areas_pkey PRIMARY KEY (id);

ALTER TABLE ONLY form_fills
    ADD CONSTRAINT form_fills_pkey PRIMARY KEY (id);

ALTER TABLE ONLY mining_companies
    ADD CONSTRAINT mining_companies_organisation_id_key UNIQUE (organisation_id);

ALTER TABLE ONLY mining_companies
    ADD CONSTRAINT mining_companies_pkey PRIMARY KEY (id);

ALTER TABLE ONLY mining_operations
    ADD CONSTRAINT mining_operations_pkey PRIMARY KEY (id);

ALTER TABLE ONLY notification_deliveries
    ADD CONSTRAINT notification_deliveries_pkey PRIMARY KEY (id);

ALTER TABLE ONLY notification_preferences
    ADD CONSTRAINT notification_preferences_pkey PRIMARY KEY (tenant_id, user_id);

ALTER TABLE ONLY notifications
    ADD CONSTRAINT notifications_pkey PRIMARY KEY (id);

ALTER TABLE ONLY opportunities
    ADD CONSTRAINT opportunities_pkey PRIMARY KEY (id);

ALTER TABLE ONLY opportunity_categories
    ADD CONSTRAINT opportunity_categories_pkey PRIMARY KEY (id);

ALTER TABLE ONLY opportunity_documents
    ADD CONSTRAINT opportunity_documents_pkey PRIMARY KEY (id);

ALTER TABLE ONLY opportunity_matches
    ADD CONSTRAINT opportunity_matches_pkey PRIMARY KEY (id);

ALTER TABLE ONLY opportunity_notes
    ADD CONSTRAINT opportunity_notes_pkey PRIMARY KEY (id);

ALTER TABLE ONLY opportunity_requirements
    ADD CONSTRAINT opportunity_requirements_pkey PRIMARY KEY (id);

ALTER TABLE ONLY opportunity_tasks
    ADD CONSTRAINT opportunity_tasks_pkey PRIMARY KEY (id);

ALTER TABLE ONLY permissions
    ADD CONSTRAINT permissions_pkey PRIMARY KEY (code);

ALTER TABLE ONLY procurement_channels
    ADD CONSTRAINT procurement_channels_pkey PRIMARY KEY (id);

ALTER TABLE ONLY procurement_contacts
    ADD CONSTRAINT procurement_contacts_pkey PRIMARY KEY (id);

ALTER TABLE ONLY procurement_organisations
    ADD CONSTRAINT procurement_organisations_pkey PRIMARY KEY (id);

ALTER TABLE ONLY rate_limit_counters
    ADD CONSTRAINT rate_limit_counters_pkey PRIMARY KEY (limiter_key, window_start);

ALTER TABLE ONLY reference_codes
    ADD CONSTRAINT reference_codes_pkey PRIMARY KEY (code_type, code);

ALTER TABLE ONLY role_permissions
    ADD CONSTRAINT role_permissions_pkey PRIMARY KEY (role_code, permission_code);

ALTER TABLE ONLY roles
    ADD CONSTRAINT roles_pkey PRIMARY KEY (code);

ALTER TABLE ONLY source_adapters
    ADD CONSTRAINT source_adapters_pkey PRIMARY KEY (code);

ALTER TABLE ONLY source_change_events
    ADD CONSTRAINT source_change_events_pkey PRIMARY KEY (id);

ALTER TABLE ONLY source_documents
    ADD CONSTRAINT source_documents_opportunity_document_id_key UNIQUE (opportunity_document_id);

ALTER TABLE ONLY source_documents
    ADD CONSTRAINT source_documents_pkey PRIMARY KEY (id);

ALTER TABLE ONLY source_observations
    ADD CONSTRAINT source_observations_pkey PRIMARY KEY (id);

ALTER TABLE ONLY source_registry
    ADD CONSTRAINT source_registry_pkey PRIMARY KEY (id);

ALTER TABLE ONLY subscription_plans
    ADD CONSTRAINT subscription_plans_code_key UNIQUE (code);

ALTER TABLE ONLY subscription_plans
    ADD CONSTRAINT subscription_plans_pkey PRIMARY KEY (id);

ALTER TABLE ONLY supplier_platforms
    ADD CONSTRAINT supplier_platforms_name_key UNIQUE (name);

ALTER TABLE ONLY supplier_platforms
    ADD CONSTRAINT supplier_platforms_pkey PRIMARY KEY (id);

ALTER TABLE ONLY system_settings
    ADD CONSTRAINT system_settings_pkey PRIMARY KEY (setting_key);

ALTER TABLE ONLY tenant_match_settings
    ADD CONSTRAINT tenant_match_settings_pkey PRIMARY KEY (tenant_id);

ALTER TABLE ONLY tenant_opportunities
    ADD CONSTRAINT tenant_opportunities_pkey PRIMARY KEY (id);

ALTER TABLE ONLY tenant_subscriptions
    ADD CONSTRAINT tenant_subscriptions_pkey PRIMARY KEY (id);

ALTER TABLE ONLY tenant_users
    ADD CONSTRAINT tenant_users_pkey PRIMARY KEY (id);

ALTER TABLE ONLY tenants
    ADD CONSTRAINT tenants_pkey PRIMARY KEY (id);

ALTER TABLE ONLY tenants
    ADD CONSTRAINT tenants_slug_key UNIQUE (slug);

ALTER TABLE ONLY user_sessions
    ADD CONSTRAINT user_sessions_pkey PRIMARY KEY (id);

ALTER TABLE ONLY user_sessions
    ADD CONSTRAINT user_sessions_refresh_token_hash_key UNIQUE (refresh_token_hash);

ALTER TABLE ONLY users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);

ALTER TABLE ONLY ai_processing_jobs
    ADD CONSTRAINT ux_ai_jobs UNIQUE (job_type, subject_id);

ALTER TABLE ONLY mining_operations
    ADD CONSTRAINT ux_mining_operations UNIQUE (mining_company_id, name);

ALTER TABLE ONLY notification_deliveries
    ADD CONSTRAINT ux_notification_deliveries UNIQUE (notification_id, channel);

ALTER TABLE ONLY notifications
    ADD CONSTRAINT ux_notifications_dedup UNIQUE (user_id, dedup_key);

ALTER TABLE ONLY opportunities
    ADD CONSTRAINT ux_opportunities_source_reference UNIQUE (source_id, source_reference);

ALTER TABLE ONLY opportunity_categories
    ADD CONSTRAINT ux_opportunity_categories UNIQUE (opportunity_id, category_type, code, provenance);

ALTER TABLE ONLY opportunity_documents
    ADD CONSTRAINT ux_opportunity_documents UNIQUE (opportunity_id, url);

ALTER TABLE ONLY opportunity_matches
    ADD CONSTRAINT ux_opportunity_matches UNIQUE (tenant_id, opportunity_id);

ALTER TABLE ONLY tenant_opportunities
    ADD CONSTRAINT ux_tenant_opportunities UNIQUE (tenant_id, opportunity_id);

ALTER TABLE ONLY tenant_users
    ADD CONSTRAINT ux_tenant_users UNIQUE (tenant_id, user_id);

CREATE INDEX ix_account_tokens_user ON account_tokens USING btree (user_id, purpose);

CREATE INDEX ix_ai_audit_feature_time ON ai_processing_audit USING btree (feature, created_at DESC);

CREATE INDEX ix_ai_audit_tenant_time ON ai_processing_audit USING btree (tenant_id, created_at DESC);

CREATE INDEX ix_ai_classification_opportunity ON ai_classification_results USING btree (opportunity_id, created_at DESC);

CREATE INDEX ix_assistant_conversations_user ON assistant_conversations USING btree (tenant_id, user_id, updated_at DESC);

CREATE INDEX ix_assistant_messages_conversation ON assistant_messages USING btree (conversation_id, created_at);

CREATE INDEX ix_audit_events_entity ON audit_events USING btree (entity_type, entity_id);

CREATE INDEX ix_audit_events_tenant_time ON audit_events USING btree (tenant_id, occurred_at DESC);

CREATE INDEX ix_bid_pipeline_history_item ON bid_pipeline_history USING btree (tenant_opportunity_id, occurred_at DESC);

CREATE INDEX ix_company_capabilities_profile ON company_capabilities USING btree (company_profile_id);

CREATE INDEX ix_company_categories_profile ON company_categories USING btree (company_profile_id);

CREATE INDEX ix_company_certifications_profile ON company_certifications USING btree (company_profile_id);

CREATE INDEX ix_company_commodities_profile ON company_commodities USING btree (company_profile_id);

CREATE INDEX ix_company_directors_profile ON company_directors USING btree (company_profile_id);

CREATE INDEX ix_company_documents_profile ON company_documents USING btree (company_profile_id);

CREATE INDEX ix_company_products_profile ON company_products USING btree (company_profile_id);

CREATE INDEX ix_company_references_profile ON company_references USING btree (company_profile_id);

CREATE INDEX ix_company_regions_profile ON company_regions USING btree (company_profile_id);

CREATE INDEX ix_company_registrations_profile ON company_registrations USING btree (company_profile_id);

CREATE INDEX ix_company_services_profile ON company_services USING btree (company_profile_id);

CREATE INDEX ix_crawl_errors_source_time ON crawl_errors USING btree (source_id, occurred_at DESC);

CREATE INDEX ix_crawl_errors_time ON crawl_errors USING btree (occurred_at DESC);

CREATE INDEX ix_crawl_job_runs_source_time ON crawl_job_runs USING btree (source_id, started_at DESC);

CREATE INDEX ix_crawl_job_runs_started ON crawl_job_runs USING btree (started_at DESC);

CREATE INDEX ix_crawl_jobs_source_time ON crawl_jobs USING btree (source_id, requested_at DESC);

CREATE INDEX ix_crawl_schedules_next_run ON crawl_schedules USING btree (next_run_at);

CREATE INDEX ix_focus_areas_user ON focus_areas USING btree (tenant_id, user_id);

CREATE INDEX ix_form_fills_item ON form_fills USING btree (tenant_id, tenant_opportunity_id);

CREATE INDEX ix_notification_deliveries_status ON notification_deliveries USING btree (status, created_at);

CREATE INDEX ix_notifications_user ON notifications USING btree (user_id, created_at DESC);

CREATE INDEX ix_opportunities_closing_date ON opportunities USING btree (closing_date);

CREATE INDEX ix_opportunities_first_discovered ON opportunities USING btree (first_discovered_at DESC);

CREATE INDEX ix_opportunities_mining_related ON opportunities USING btree (mining_related) WHERE mining_related;

CREATE INDEX ix_opportunities_org ON opportunities USING btree (organisation_id);

CREATE INDEX ix_opportunities_province ON opportunities USING btree (province);

CREATE INDEX ix_opportunities_reference_lower ON opportunities USING btree (lower((reference_number)::text));

CREATE INDEX ix_opportunities_search ON opportunities USING gin (search_vector);

CREATE INDEX ix_opportunities_status ON opportunities USING btree (status);

CREATE INDEX ix_opportunities_submission ON opportunities USING btree (submission_method);

CREATE INDEX ix_opportunities_title_search ON opportunities USING gin (title_vector);

CREATE INDEX ix_opportunity_matches_tenant_score ON opportunity_matches USING btree (tenant_id, score DESC);

CREATE INDEX ix_opportunity_notes_item ON opportunity_notes USING btree (tenant_opportunity_id, created_at DESC);

CREATE INDEX ix_opportunity_requirements_opportunity ON opportunity_requirements USING btree (opportunity_id);

CREATE INDEX ix_opportunity_requirements_type ON opportunity_requirements USING btree (requirement_type, value);

CREATE INDEX ix_opportunity_tasks_tenant ON opportunity_tasks USING btree (tenant_id, status, due_at);

CREATE INDEX ix_procurement_channels_org ON procurement_channels USING btree (organisation_id);

CREATE INDEX ix_procurement_contacts_org ON procurement_contacts USING btree (organisation_id);

CREATE INDEX ix_procurement_organisations_sector ON procurement_organisations USING btree (sector);

CREATE INDEX ix_rate_limit_counters_window ON rate_limit_counters USING btree (window_start);

CREATE INDEX ix_source_change_events_opportunity ON source_change_events USING btree (opportunity_id, detected_at DESC);

CREATE INDEX ix_source_change_events_time ON source_change_events USING btree (detected_at DESC);

CREATE INDEX ix_source_documents_opportunity ON source_documents USING btree (opportunity_id);

CREATE INDEX ix_source_documents_status ON source_documents USING btree (status, next_attempt_at);

CREATE INDEX ix_source_documents_text ON source_documents USING gin (text_vector);

CREATE INDEX ix_source_observations_run ON source_observations USING btree (run_id);

CREATE INDEX ix_source_observations_source_time ON source_observations USING btree (source_id, fetched_at DESC);

CREATE INDEX ix_source_registry_org ON source_registry USING btree (organisation_id);

CREATE INDEX ix_source_registry_status ON source_registry USING btree (integration_status);

CREATE INDEX ix_tenant_opportunities_assignee ON tenant_opportunities USING btree (assigned_to);

CREATE INDEX ix_tenant_opportunities_tenant_stage ON tenant_opportunities USING btree (tenant_id, stage);

CREATE INDEX ix_tenant_subscriptions_tenant ON tenant_subscriptions USING btree (tenant_id);

CREATE INDEX ix_tenant_users_user ON tenant_users USING btree (user_id);

CREATE INDEX ix_user_sessions_user ON user_sessions USING btree (user_id);

CREATE UNIQUE INDEX ux_account_tokens_hash ON account_tokens USING btree (token_hash);

CREATE UNIQUE INDEX ux_procurement_organisations_external ON procurement_organisations USING btree (external_source, external_id) WHERE (external_source IS NOT NULL);

CREATE UNIQUE INDEX ux_procurement_organisations_name ON procurement_organisations USING btree (lower((name)::text));

CREATE UNIQUE INDEX ux_source_registry_name ON source_registry USING btree (lower((name)::text));

CREATE UNIQUE INDEX ux_users_email_lower ON users USING btree (lower((email)::text));

ALTER TABLE ONLY account_tokens
    ADD CONSTRAINT account_tokens_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id) ON DELETE CASCADE;

ALTER TABLE ONLY account_tokens
    ADD CONSTRAINT account_tokens_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE ONLY ai_classification_results
    ADD CONSTRAINT ai_classification_results_opportunity_id_fkey FOREIGN KEY (opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY ai_classification_results
    ADD CONSTRAINT ai_classification_results_overridden_by_fkey FOREIGN KEY (overridden_by) REFERENCES users(id);

ALTER TABLE ONLY ai_processing_audit
    ADD CONSTRAINT ai_processing_audit_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY ai_processing_audit
    ADD CONSTRAINT ai_processing_audit_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id);

ALTER TABLE ONLY assistant_conversations
    ADD CONSTRAINT assistant_conversations_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY assistant_conversations
    ADD CONSTRAINT assistant_conversations_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id);

ALTER TABLE ONLY assistant_messages
    ADD CONSTRAINT assistant_messages_conversation_id_fkey FOREIGN KEY (conversation_id) REFERENCES assistant_conversations(id) ON DELETE CASCADE;

ALTER TABLE ONLY assistant_messages
    ADD CONSTRAINT assistant_messages_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY bid_decisions
    ADD CONSTRAINT bid_decisions_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES users(id);

ALTER TABLE ONLY bid_decisions
    ADD CONSTRAINT bid_decisions_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY bid_decisions
    ADD CONSTRAINT bid_decisions_tenant_opportunity_id_fkey FOREIGN KEY (tenant_opportunity_id) REFERENCES tenant_opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY bid_documents
    ADD CONSTRAINT bid_documents_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY bid_documents
    ADD CONSTRAINT bid_documents_tenant_opportunity_id_fkey FOREIGN KEY (tenant_opportunity_id) REFERENCES tenant_opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY bid_pipeline_history
    ADD CONSTRAINT bid_pipeline_history_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY bid_pipeline_history
    ADD CONSTRAINT bid_pipeline_history_tenant_opportunity_id_fkey FOREIGN KEY (tenant_opportunity_id) REFERENCES tenant_opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY bid_team_members
    ADD CONSTRAINT bid_team_members_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY bid_team_members
    ADD CONSTRAINT bid_team_members_tenant_opportunity_id_fkey FOREIGN KEY (tenant_opportunity_id) REFERENCES tenant_opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY bid_team_members
    ADD CONSTRAINT bid_team_members_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id);

ALTER TABLE ONLY company_capabilities
    ADD CONSTRAINT company_capabilities_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_capabilities
    ADD CONSTRAINT company_capabilities_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_categories
    ADD CONSTRAINT company_categories_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_categories
    ADD CONSTRAINT company_categories_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_certifications
    ADD CONSTRAINT company_certifications_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_certifications
    ADD CONSTRAINT company_certifications_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_commodities
    ADD CONSTRAINT company_commodities_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_commodities
    ADD CONSTRAINT company_commodities_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_directors
    ADD CONSTRAINT company_directors_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_documents
    ADD CONSTRAINT company_documents_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_documents
    ADD CONSTRAINT company_documents_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_products
    ADD CONSTRAINT company_products_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_products
    ADD CONSTRAINT company_products_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_profiles
    ADD CONSTRAINT company_profiles_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_references
    ADD CONSTRAINT company_references_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_references
    ADD CONSTRAINT company_references_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_regions
    ADD CONSTRAINT company_regions_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_regions
    ADD CONSTRAINT company_regions_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_registrations
    ADD CONSTRAINT company_registrations_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_registrations
    ADD CONSTRAINT company_registrations_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY company_services
    ADD CONSTRAINT company_services_company_profile_id_fkey FOREIGN KEY (company_profile_id) REFERENCES company_profiles(id) ON DELETE CASCADE;

ALTER TABLE ONLY company_services
    ADD CONSTRAINT company_services_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY crawl_errors
    ADD CONSTRAINT crawl_errors_run_id_fkey FOREIGN KEY (run_id) REFERENCES crawl_job_runs(id);

ALTER TABLE ONLY crawl_errors
    ADD CONSTRAINT crawl_errors_source_id_fkey FOREIGN KEY (source_id) REFERENCES source_registry(id);

ALTER TABLE ONLY crawl_job_runs
    ADD CONSTRAINT crawl_job_runs_job_id_fkey FOREIGN KEY (job_id) REFERENCES crawl_jobs(id);

ALTER TABLE ONLY crawl_job_runs
    ADD CONSTRAINT crawl_job_runs_source_id_fkey FOREIGN KEY (source_id) REFERENCES source_registry(id);

ALTER TABLE ONLY crawl_jobs
    ADD CONSTRAINT crawl_jobs_source_id_fkey FOREIGN KEY (source_id) REFERENCES source_registry(id);

ALTER TABLE ONLY crawl_schedules
    ADD CONSTRAINT crawl_schedules_source_id_fkey FOREIGN KEY (source_id) REFERENCES source_registry(id) ON DELETE CASCADE;

ALTER TABLE ONLY focus_areas
    ADD CONSTRAINT focus_areas_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY focus_areas
    ADD CONSTRAINT focus_areas_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id);

ALTER TABLE ONLY form_fills
    ADD CONSTRAINT form_fills_bid_document_id_fkey FOREIGN KEY (bid_document_id) REFERENCES bid_documents(id) ON DELETE SET NULL;

ALTER TABLE ONLY form_fills
    ADD CONSTRAINT form_fills_source_document_id_fkey FOREIGN KEY (source_document_id) REFERENCES source_documents(id) ON DELETE SET NULL;

ALTER TABLE ONLY form_fills
    ADD CONSTRAINT form_fills_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY form_fills
    ADD CONSTRAINT form_fills_tenant_opportunity_id_fkey FOREIGN KEY (tenant_opportunity_id) REFERENCES tenant_opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY mining_companies
    ADD CONSTRAINT mining_companies_organisation_id_fkey FOREIGN KEY (organisation_id) REFERENCES procurement_organisations(id);

ALTER TABLE ONLY mining_operations
    ADD CONSTRAINT mining_operations_mining_company_id_fkey FOREIGN KEY (mining_company_id) REFERENCES mining_companies(id);

ALTER TABLE ONLY notification_deliveries
    ADD CONSTRAINT notification_deliveries_notification_id_fkey FOREIGN KEY (notification_id) REFERENCES notifications(id) ON DELETE CASCADE;

ALTER TABLE ONLY notification_preferences
    ADD CONSTRAINT notification_preferences_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY notification_preferences
    ADD CONSTRAINT notification_preferences_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id);

ALTER TABLE ONLY notifications
    ADD CONSTRAINT notifications_opportunity_id_fkey FOREIGN KEY (opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY notifications
    ADD CONSTRAINT notifications_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY notifications
    ADD CONSTRAINT notifications_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id);

ALTER TABLE ONLY opportunities
    ADD CONSTRAINT opportunities_duplicate_of_id_fkey FOREIGN KEY (duplicate_of_id) REFERENCES opportunities(id);

ALTER TABLE ONLY opportunities
    ADD CONSTRAINT opportunities_last_run_id_fkey FOREIGN KEY (last_run_id) REFERENCES crawl_job_runs(id);

ALTER TABLE ONLY opportunities
    ADD CONSTRAINT opportunities_organisation_id_fkey FOREIGN KEY (organisation_id) REFERENCES procurement_organisations(id);

ALTER TABLE ONLY opportunities
    ADD CONSTRAINT opportunities_source_id_fkey FOREIGN KEY (source_id) REFERENCES source_registry(id);

ALTER TABLE ONLY opportunity_categories
    ADD CONSTRAINT opportunity_categories_opportunity_id_fkey FOREIGN KEY (opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY opportunity_documents
    ADD CONSTRAINT opportunity_documents_opportunity_id_fkey FOREIGN KEY (opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY opportunity_matches
    ADD CONSTRAINT opportunity_matches_opportunity_id_fkey FOREIGN KEY (opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY opportunity_matches
    ADD CONSTRAINT opportunity_matches_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY opportunity_notes
    ADD CONSTRAINT opportunity_notes_author_id_fkey FOREIGN KEY (author_id) REFERENCES users(id);

ALTER TABLE ONLY opportunity_notes
    ADD CONSTRAINT opportunity_notes_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY opportunity_notes
    ADD CONSTRAINT opportunity_notes_tenant_opportunity_id_fkey FOREIGN KEY (tenant_opportunity_id) REFERENCES tenant_opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY opportunity_requirements
    ADD CONSTRAINT opportunity_requirements_opportunity_id_fkey FOREIGN KEY (opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY opportunity_requirements
    ADD CONSTRAINT opportunity_requirements_source_document_id_fkey FOREIGN KEY (source_document_id) REFERENCES source_documents(id) ON DELETE SET NULL;

ALTER TABLE ONLY opportunity_tasks
    ADD CONSTRAINT opportunity_tasks_assignee_id_fkey FOREIGN KEY (assignee_id) REFERENCES users(id);

ALTER TABLE ONLY opportunity_tasks
    ADD CONSTRAINT opportunity_tasks_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY opportunity_tasks
    ADD CONSTRAINT opportunity_tasks_tenant_opportunity_id_fkey FOREIGN KEY (tenant_opportunity_id) REFERENCES tenant_opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY procurement_channels
    ADD CONSTRAINT procurement_channels_organisation_id_fkey FOREIGN KEY (organisation_id) REFERENCES procurement_organisations(id);

ALTER TABLE ONLY procurement_channels
    ADD CONSTRAINT procurement_channels_supplier_platform_id_fkey FOREIGN KEY (supplier_platform_id) REFERENCES supplier_platforms(id);

ALTER TABLE ONLY procurement_contacts
    ADD CONSTRAINT procurement_contacts_organisation_id_fkey FOREIGN KEY (organisation_id) REFERENCES procurement_organisations(id);

ALTER TABLE ONLY role_permissions
    ADD CONSTRAINT role_permissions_permission_code_fkey FOREIGN KEY (permission_code) REFERENCES permissions(code);

ALTER TABLE ONLY role_permissions
    ADD CONSTRAINT role_permissions_role_code_fkey FOREIGN KEY (role_code) REFERENCES roles(code);

ALTER TABLE ONLY source_change_events
    ADD CONSTRAINT source_change_events_opportunity_id_fkey FOREIGN KEY (opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY source_change_events
    ADD CONSTRAINT source_change_events_run_id_fkey FOREIGN KEY (run_id) REFERENCES crawl_job_runs(id);

ALTER TABLE ONLY source_change_events
    ADD CONSTRAINT source_change_events_source_id_fkey FOREIGN KEY (source_id) REFERENCES source_registry(id);

ALTER TABLE ONLY source_documents
    ADD CONSTRAINT source_documents_opportunity_document_id_fkey FOREIGN KEY (opportunity_document_id) REFERENCES opportunity_documents(id) ON DELETE CASCADE;

ALTER TABLE ONLY source_documents
    ADD CONSTRAINT source_documents_opportunity_id_fkey FOREIGN KEY (opportunity_id) REFERENCES opportunities(id) ON DELETE CASCADE;

ALTER TABLE ONLY source_observations
    ADD CONSTRAINT source_observations_run_id_fkey FOREIGN KEY (run_id) REFERENCES crawl_job_runs(id);

ALTER TABLE ONLY source_observations
    ADD CONSTRAINT source_observations_source_id_fkey FOREIGN KEY (source_id) REFERENCES source_registry(id);

ALTER TABLE ONLY source_registry
    ADD CONSTRAINT source_registry_adapter_type_fkey FOREIGN KEY (adapter_type) REFERENCES source_adapters(code);

ALTER TABLE ONLY source_registry
    ADD CONSTRAINT source_registry_organisation_id_fkey FOREIGN KEY (organisation_id) REFERENCES procurement_organisations(id);

ALTER TABLE ONLY tenant_match_settings
    ADD CONSTRAINT tenant_match_settings_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY tenant_opportunities
    ADD CONSTRAINT tenant_opportunities_assigned_to_fkey FOREIGN KEY (assigned_to) REFERENCES users(id);

ALTER TABLE ONLY tenant_opportunities
    ADD CONSTRAINT tenant_opportunities_opportunity_id_fkey FOREIGN KEY (opportunity_id) REFERENCES opportunities(id);

ALTER TABLE ONLY tenant_opportunities
    ADD CONSTRAINT tenant_opportunities_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY tenant_subscriptions
    ADD CONSTRAINT tenant_subscriptions_plan_id_fkey FOREIGN KEY (plan_id) REFERENCES subscription_plans(id);

ALTER TABLE ONLY tenant_subscriptions
    ADD CONSTRAINT tenant_subscriptions_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY tenant_users
    ADD CONSTRAINT tenant_users_role_code_fkey FOREIGN KEY (role_code) REFERENCES roles(code);

ALTER TABLE ONLY tenant_users
    ADD CONSTRAINT tenant_users_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY tenant_users
    ADD CONSTRAINT tenant_users_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id);

ALTER TABLE ONLY user_sessions
    ADD CONSTRAINT user_sessions_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES tenants(id);

ALTER TABLE ONLY user_sessions
    ADD CONSTRAINT user_sessions_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id);

