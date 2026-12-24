-- the schema of version 1.2.0, as pg_dump printed it

CREATE TABLE public.admins (
    user_id bigint NOT NULL,
    username character varying(32),
    created_at timestamp with time zone NOT NULL
);
CREATE TABLE public.allowed_chats (
    chat_id bigint NOT NULL,
    title character varying(70),
    created_at timestamp with time zone NOT NULL
);
CREATE TABLE public.banned_users (
    user_id bigint NOT NULL,
    username character varying(32),
    first_name character varying(64) NOT NULL,
    reason character varying(150),
    banned_at timestamp with time zone NOT NULL
);
CREATE TABLE public.chat_messages (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    role character varying(30) NOT NULL,
    content text NOT NULL,
    created_at timestamp with time zone NOT NULL
);
CREATE SEQUENCE public.chat_messages_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;
ALTER SEQUENCE public.chat_messages_id_seq OWNED BY public.chat_messages.id;
CREATE TABLE public.command_states (
    command_name character varying(40) NOT NULL,
    is_disabled boolean NOT NULL,
    updated_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL
);
CREATE TABLE public.schema_version (
    version integer NOT NULL,
    applied_at timestamp with time zone NOT NULL
);
CREATE TABLE public.settings (
    key character varying(50) NOT NULL,
    value character varying(250) NOT NULL,
    updated_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL
);
CREATE TABLE public.slowmode_usage (
    user_id bigint NOT NULL,
    usage_count integer DEFAULT 1 NOT NULL,
    last_used_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL
);
ALTER TABLE ONLY public.chat_messages ALTER COLUMN id SET DEFAULT nextval('public.chat_messages_id_seq'::regclass);
ALTER TABLE ONLY public.admins
    ADD CONSTRAINT admins_pkey PRIMARY KEY (user_id);
ALTER TABLE ONLY public.allowed_chats
    ADD CONSTRAINT allowed_chats_pkey PRIMARY KEY (chat_id);
ALTER TABLE ONLY public.banned_users
    ADD CONSTRAINT banned_users_pkey PRIMARY KEY (user_id);
ALTER TABLE ONLY public.chat_messages
    ADD CONSTRAINT chat_messages_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.command_states
    ADD CONSTRAINT command_states_pkey PRIMARY KEY (command_name);
ALTER TABLE ONLY public.schema_version
    ADD CONSTRAINT schema_version_pkey PRIMARY KEY (version);
ALTER TABLE ONLY public.settings
    ADD CONSTRAINT settings_pkey PRIMARY KEY (key);
ALTER TABLE ONLY public.slowmode_usage
    ADD CONSTRAINT slowmode_usage_pkey PRIMARY KEY (user_id);
CREATE INDEX chat_messages_user_id_id ON public.chat_messages USING btree (user_id, id);

INSERT INTO public.schema_version VALUES (1, now());
