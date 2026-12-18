CREATE TABLE students (
    id              BIGINT IDENTITY(1,1) NOT NULL,
    first_name      NVARCHAR(100)        NOT NULL,
    last_name       NVARCHAR(100)        NOT NULL,
    email           NVARCHAR(254)        NOT NULL,
    phone_number    NVARCHAR(20)         NOT NULL,
    date_of_birth   DATE                 NOT NULL,
    gender          NVARCHAR(10)         NOT NULL,
    course          NVARCHAR(50)         NOT NULL,
    enrollment_date DATE                 NOT NULL,
    created_at      DATETIMEOFFSET       NOT NULL CONSTRAINT df_students_created_at DEFAULT SYSDATETIMEOFFSET(),
    updated_at      DATETIMEOFFSET       NOT NULL CONSTRAINT df_students_updated_at DEFAULT SYSDATETIMEOFFSET(),
    CONSTRAINT pk_students PRIMARY KEY (id),
    CONSTRAINT uq_students_email UNIQUE (email),
    CONSTRAINT ck_students_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    CONSTRAINT ck_students_course CHECK (course IN (
        'COMPUTER_SCIENCE',
        'INFORMATION_TECHNOLOGY',
        'BUSINESS_ADMINISTRATION',
        'MECHANICAL_ENGINEERING',
        'ELECTRICAL_ENGINEERING'))
);
