--
-- PostgreSQL database dump
--

\restrict t1OKxFs9X8OepWQ9U50yJsf2OeHTT6V4BkMzWwignE5RgPVDANtHtyzHBqPL33x

-- Dumped from database version 16.16
-- Dumped by pg_dump version 18.1

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: fuel_credit_slips; Type: TABLE; Schema: public; Owner: erpai
--

CREATE TABLE public.fuel_credit_slips (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    company_id bigint NOT NULL,
    branch_id bigint NOT NULL,
    shift_id bigint NOT NULL,
    slip_no character varying(60) NOT NULL,
    customer_id bigint NOT NULL,
    vehicle_no character varying(80) NOT NULL,
    driver_name character varying(150),
    fuel_item_id bigint NOT NULL,
    liters numeric(18,3) DEFAULT 0 NOT NULL,
    unit_price numeric(18,2) DEFAULT 0 NOT NULL,
    amount numeric(19,4) DEFAULT 0 NOT NULL,
    sales_invoice_id bigint,
    notes text,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    fiscal_year_id bigint NOT NULL
);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN id SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN tenant_id SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN company_id SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN branch_id SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN shift_id SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN slip_no SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN customer_id SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN vehicle_no SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN driver_name SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN fuel_item_id SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN liters SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN unit_price SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN amount SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN sales_invoice_id SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN notes SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN created_by SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN updated_by SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN created_at SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN updated_at SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN version SET (pg_attver=1030810544);
ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN fiscal_year_id SET (pg_attver=1030860576);


ALTER TABLE public.fuel_credit_slips OWNER TO erpai;

--
-- Name: fuel_credit_slips_id_seq; Type: SEQUENCE; Schema: public; Owner: erpai
--

CREATE SEQUENCE public.fuel_credit_slips_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.fuel_credit_slips_id_seq OWNER TO erpai;

--
-- Name: fuel_credit_slips_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: erpai
--

ALTER SEQUENCE public.fuel_credit_slips_id_seq OWNED BY public.fuel_credit_slips.id;


--
-- Name: fuel_meter_shifts; Type: TABLE; Schema: public; Owner: erpai
--

CREATE TABLE public.fuel_meter_shifts (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    company_id bigint NOT NULL,
    branch_id bigint NOT NULL,
    shift_number character varying(60) NOT NULL,
    shift_date date NOT NULL,
    shift_name character varying(20) NOT NULL,
    attendant_name character varying(150),
    cashier_user_id bigint,
    status character varying(20) DEFAULT 'OPEN'::character varying NOT NULL,
    total_gross_liters numeric(18,3) DEFAULT 0 NOT NULL,
    total_testing_liters numeric(18,3) DEFAULT 0 NOT NULL,
    total_net_liters numeric(18,3) DEFAULT 0 NOT NULL,
    total_sales_amount numeric(19,4) DEFAULT 0 NOT NULL,
    total_cash_collected numeric(19,4) DEFAULT 0 NOT NULL,
    total_digital_collected numeric(19,4) DEFAULT 0 NOT NULL,
    total_credit_amount numeric(19,4) DEFAULT 0 NOT NULL,
    cash_short_over numeric(19,4) DEFAULT 0 NOT NULL,
    notes text,
    closed_at timestamp without time zone,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    fiscal_year_id bigint NOT NULL,
    walk_in_invoiced boolean DEFAULT false NOT NULL
);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN id SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN tenant_id SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN company_id SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN branch_id SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN shift_number SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN shift_date SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN shift_name SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN attendant_name SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN cashier_user_id SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN status SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN total_gross_liters SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN total_testing_liters SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN total_net_liters SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN total_sales_amount SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN total_cash_collected SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN total_digital_collected SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN total_credit_amount SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN cash_short_over SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN notes SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN closed_at SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN created_by SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN updated_by SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN created_at SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN updated_at SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN version SET (pg_attver=1030721184);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN fiscal_year_id SET (pg_attver=1030859992);
ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN walk_in_invoiced SET (pg_attver=1040556272);


ALTER TABLE public.fuel_meter_shifts OWNER TO erpai;

--
-- Name: fuel_meter_shifts_id_seq; Type: SEQUENCE; Schema: public; Owner: erpai
--

CREATE SEQUENCE public.fuel_meter_shifts_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.fuel_meter_shifts_id_seq OWNER TO erpai;

--
-- Name: fuel_meter_shifts_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: erpai
--

ALTER SEQUENCE public.fuel_meter_shifts_id_seq OWNED BY public.fuel_meter_shifts.id;


--
-- Name: fuel_nozzle_shift_readings; Type: TABLE; Schema: public; Owner: erpai
--

CREATE TABLE public.fuel_nozzle_shift_readings (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    company_id bigint NOT NULL,
    branch_id bigint NOT NULL,
    shift_id bigint NOT NULL,
    nozzle_id bigint NOT NULL,
    opening_meter numeric(18,3) NOT NULL,
    closing_meter numeric(18,3),
    gross_liters numeric(18,3) DEFAULT 0 NOT NULL,
    testing_liters numeric(18,3) DEFAULT 0 NOT NULL,
    net_billable_liters numeric(18,3) DEFAULT 0 NOT NULL,
    unit_price numeric(18,2) DEFAULT 0 NOT NULL,
    sales_amount numeric(19,4) DEFAULT 0 NOT NULL,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version integer DEFAULT 0 NOT NULL
);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN id SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN tenant_id SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN company_id SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN branch_id SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN shift_id SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN nozzle_id SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN opening_meter SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN closing_meter SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN gross_liters SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN testing_liters SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN net_billable_liters SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN unit_price SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN sales_amount SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN created_by SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN updated_by SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN created_at SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN updated_at SET (pg_attver=1030768688);
ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN version SET (pg_attver=1030768688);


ALTER TABLE public.fuel_nozzle_shift_readings OWNER TO erpai;

--
-- Name: fuel_nozzle_shift_readings_id_seq; Type: SEQUENCE; Schema: public; Owner: erpai
--

CREATE SEQUENCE public.fuel_nozzle_shift_readings_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.fuel_nozzle_shift_readings_id_seq OWNER TO erpai;

--
-- Name: fuel_nozzle_shift_readings_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: erpai
--

ALTER SEQUENCE public.fuel_nozzle_shift_readings_id_seq OWNED BY public.fuel_nozzle_shift_readings.id;


--
-- Name: fuel_nozzles; Type: TABLE; Schema: public; Owner: erpai
--

CREATE TABLE public.fuel_nozzles (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    company_id bigint NOT NULL,
    branch_id bigint NOT NULL,
    code character varying(40) NOT NULL,
    name character varying(150) NOT NULL,
    dispenser_name character varying(150),
    tank_id bigint NOT NULL,
    fuel_item_id bigint NOT NULL,
    current_meter_reading numeric(18,3) DEFAULT 0 NOT NULL,
    unit_price numeric(18,2) DEFAULT 0 NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version integer DEFAULT 0 NOT NULL
);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN id SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN tenant_id SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN company_id SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN branch_id SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN code SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN name SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN dispenser_name SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN tank_id SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN fuel_item_id SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN current_meter_reading SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN unit_price SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN is_active SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN created_by SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN updated_by SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN created_at SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN updated_at SET (pg_attver=1030647360);
ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN version SET (pg_attver=1030647360);


ALTER TABLE public.fuel_nozzles OWNER TO erpai;

--
-- Name: fuel_nozzles_id_seq; Type: SEQUENCE; Schema: public; Owner: erpai
--

CREATE SEQUENCE public.fuel_nozzles_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.fuel_nozzles_id_seq OWNER TO erpai;

--
-- Name: fuel_nozzles_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: erpai
--

ALTER SEQUENCE public.fuel_nozzles_id_seq OWNED BY public.fuel_nozzles.id;


--
-- Name: fuel_tank_dips; Type: TABLE; Schema: public; Owner: erpai
--

CREATE TABLE public.fuel_tank_dips (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    company_id bigint NOT NULL,
    branch_id bigint NOT NULL,
    tank_id bigint NOT NULL,
    dip_date date NOT NULL,
    dip_mm numeric(12,2) NOT NULL,
    physical_liters numeric(18,3) NOT NULL,
    book_liters numeric(18,3) NOT NULL,
    variance_liters numeric(18,3) NOT NULL,
    water_level_mm numeric(12,2),
    temperature_c numeric(8,2),
    notes text,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    stock_adjustment_id bigint,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version integer DEFAULT 0 NOT NULL,
    fiscal_year_id bigint NOT NULL
);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN id SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN tenant_id SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN company_id SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN branch_id SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN tank_id SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN dip_date SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN dip_mm SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN physical_liters SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN book_liters SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN variance_liters SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN water_level_mm SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN temperature_c SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN notes SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN status SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN stock_adjustment_id SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN created_by SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN updated_by SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN created_at SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN updated_at SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN version SET (pg_attver=1030685976);
ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN fiscal_year_id SET (pg_attver=1030861144);


ALTER TABLE public.fuel_tank_dips OWNER TO erpai;

--
-- Name: fuel_tank_dips_id_seq; Type: SEQUENCE; Schema: public; Owner: erpai
--

CREATE SEQUENCE public.fuel_tank_dips_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.fuel_tank_dips_id_seq OWNER TO erpai;

--
-- Name: fuel_tank_dips_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: erpai
--

ALTER SEQUENCE public.fuel_tank_dips_id_seq OWNED BY public.fuel_tank_dips.id;


--
-- Name: fuel_tanks; Type: TABLE; Schema: public; Owner: erpai
--

CREATE TABLE public.fuel_tanks (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    company_id bigint NOT NULL,
    branch_id bigint NOT NULL,
    code character varying(40) NOT NULL,
    name character varying(150) NOT NULL,
    fuel_item_id bigint NOT NULL,
    warehouse_id bigint NOT NULL,
    capacity_liters numeric(18,3) DEFAULT 0 NOT NULL,
    current_book_liters numeric(18,3) DEFAULT 0 NOT NULL,
    last_dip_mm numeric(12,2),
    last_dip_liters numeric(18,3),
    last_dip_at timestamp without time zone,
    is_active boolean DEFAULT true NOT NULL,
    created_by character varying(100),
    updated_by character varying(100),
    created_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version integer DEFAULT 0 NOT NULL
);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN id SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN tenant_id SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN company_id SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN branch_id SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN code SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN name SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN fuel_item_id SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN warehouse_id SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN capacity_liters SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN current_book_liters SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN last_dip_mm SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN last_dip_liters SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN last_dip_at SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN is_active SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN created_by SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN updated_by SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN created_at SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN updated_at SET (pg_attver=1030617728);
ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN version SET (pg_attver=1030617728);


ALTER TABLE public.fuel_tanks OWNER TO erpai;

--
-- Name: fuel_tanks_id_seq; Type: SEQUENCE; Schema: public; Owner: erpai
--

CREATE SEQUENCE public.fuel_tanks_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE public.fuel_tanks_id_seq OWNER TO erpai;

--
-- Name: fuel_tanks_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: erpai
--

ALTER SEQUENCE public.fuel_tanks_id_seq OWNED BY public.fuel_tanks.id;


--
-- Name: fuel_credit_slips id; Type: DEFAULT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_credit_slips ALTER COLUMN id SET DEFAULT nextval('public.fuel_credit_slips_id_seq'::regclass);


--
-- Name: fuel_meter_shifts id; Type: DEFAULT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_meter_shifts ALTER COLUMN id SET DEFAULT nextval('public.fuel_meter_shifts_id_seq'::regclass);


--
-- Name: fuel_nozzle_shift_readings id; Type: DEFAULT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_nozzle_shift_readings ALTER COLUMN id SET DEFAULT nextval('public.fuel_nozzle_shift_readings_id_seq'::regclass);


--
-- Name: fuel_nozzles id; Type: DEFAULT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_nozzles ALTER COLUMN id SET DEFAULT nextval('public.fuel_nozzles_id_seq'::regclass);


--
-- Name: fuel_tank_dips id; Type: DEFAULT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_tank_dips ALTER COLUMN id SET DEFAULT nextval('public.fuel_tank_dips_id_seq'::regclass);


--
-- Name: fuel_tanks id; Type: DEFAULT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_tanks ALTER COLUMN id SET DEFAULT nextval('public.fuel_tanks_id_seq'::regclass);


--
-- Name: fuel_credit_slips fuel_credit_slips_pkey; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_credit_slips
    ADD CONSTRAINT fuel_credit_slips_pkey PRIMARY KEY (id);


--
-- Name: fuel_meter_shifts fuel_meter_shifts_pkey; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_meter_shifts
    ADD CONSTRAINT fuel_meter_shifts_pkey PRIMARY KEY (id);


--
-- Name: fuel_nozzle_shift_readings fuel_nozzle_shift_readings_pkey; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_nozzle_shift_readings
    ADD CONSTRAINT fuel_nozzle_shift_readings_pkey PRIMARY KEY (id);


--
-- Name: fuel_nozzles fuel_nozzles_pkey; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_nozzles
    ADD CONSTRAINT fuel_nozzles_pkey PRIMARY KEY (id);


--
-- Name: fuel_tank_dips fuel_tank_dips_pkey; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_tank_dips
    ADD CONSTRAINT fuel_tank_dips_pkey PRIMARY KEY (id);


--
-- Name: fuel_tanks fuel_tanks_pkey; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_tanks
    ADD CONSTRAINT fuel_tanks_pkey PRIMARY KEY (id);


--
-- Name: fuel_meter_shifts uk_fuel_meter_shifts_number; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_meter_shifts
    ADD CONSTRAINT uk_fuel_meter_shifts_number UNIQUE (tenant_id, company_id, shift_number);


--
-- Name: fuel_nozzle_shift_readings uk_fuel_nozzle_shift_reading; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_nozzle_shift_readings
    ADD CONSTRAINT uk_fuel_nozzle_shift_reading UNIQUE (shift_id, nozzle_id);


--
-- Name: fuel_nozzles uk_fuel_nozzles_scope_code; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_nozzles
    ADD CONSTRAINT uk_fuel_nozzles_scope_code UNIQUE (tenant_id, company_id, branch_id, code);


--
-- Name: fuel_tanks uk_fuel_tanks_scope_code; Type: CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_tanks
    ADD CONSTRAINT uk_fuel_tanks_scope_code UNIQUE (tenant_id, company_id, branch_id, code);


--
-- Name: idx_fuel_credit_slips_fy; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_credit_slips_fy ON public.fuel_credit_slips USING btree (tenant_id, company_id, fiscal_year_id, branch_id, shift_id);


--
-- Name: idx_fuel_credit_slips_scope; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_credit_slips_scope ON public.fuel_credit_slips USING btree (tenant_id, company_id, branch_id, shift_id);


--
-- Name: idx_fuel_meter_shifts_fy; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_meter_shifts_fy ON public.fuel_meter_shifts USING btree (tenant_id, company_id, fiscal_year_id, branch_id, shift_date);


--
-- Name: idx_fuel_meter_shifts_scope; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_meter_shifts_scope ON public.fuel_meter_shifts USING btree (tenant_id, company_id, branch_id, shift_date);


--
-- Name: idx_fuel_nozzle_shift_readings_scope; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_nozzle_shift_readings_scope ON public.fuel_nozzle_shift_readings USING btree (tenant_id, company_id, branch_id);


--
-- Name: idx_fuel_nozzles_scope; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_nozzles_scope ON public.fuel_nozzles USING btree (tenant_id, company_id, branch_id);


--
-- Name: idx_fuel_shifts_walk_in_invoiced; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_shifts_walk_in_invoiced ON public.fuel_meter_shifts USING btree (tenant_id, company_id, walk_in_invoiced, status);


--
-- Name: idx_fuel_tank_dips_fy; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_tank_dips_fy ON public.fuel_tank_dips USING btree (tenant_id, company_id, fiscal_year_id, branch_id, dip_date);


--
-- Name: idx_fuel_tank_dips_scope; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_tank_dips_scope ON public.fuel_tank_dips USING btree (tenant_id, company_id, branch_id, dip_date);


--
-- Name: idx_fuel_tanks_scope; Type: INDEX; Schema: public; Owner: erpai
--

CREATE INDEX idx_fuel_tanks_scope ON public.fuel_tanks USING btree (tenant_id, company_id, branch_id);


--
-- Name: fuel_credit_slips fuel_credit_slips_shift_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_credit_slips
    ADD CONSTRAINT fuel_credit_slips_shift_id_fkey FOREIGN KEY (shift_id) REFERENCES public.fuel_meter_shifts(id) ON DELETE CASCADE;


--
-- Name: fuel_nozzle_shift_readings fuel_nozzle_shift_readings_nozzle_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_nozzle_shift_readings
    ADD CONSTRAINT fuel_nozzle_shift_readings_nozzle_id_fkey FOREIGN KEY (nozzle_id) REFERENCES public.fuel_nozzles(id);


--
-- Name: fuel_nozzle_shift_readings fuel_nozzle_shift_readings_shift_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_nozzle_shift_readings
    ADD CONSTRAINT fuel_nozzle_shift_readings_shift_id_fkey FOREIGN KEY (shift_id) REFERENCES public.fuel_meter_shifts(id) ON DELETE CASCADE;


--
-- Name: fuel_nozzles fuel_nozzles_tank_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_nozzles
    ADD CONSTRAINT fuel_nozzles_tank_id_fkey FOREIGN KEY (tank_id) REFERENCES public.fuel_tanks(id);


--
-- Name: fuel_tank_dips fuel_tank_dips_tank_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: erpai
--

ALTER TABLE ONLY public.fuel_tank_dips
    ADD CONSTRAINT fuel_tank_dips_tank_id_fkey FOREIGN KEY (tank_id) REFERENCES public.fuel_tanks(id);


--
-- PostgreSQL database dump complete
--

\unrestrict t1OKxFs9X8OepWQ9U50yJsf2OeHTT6V4BkMzWwignE5RgPVDANtHtyzHBqPL33x

