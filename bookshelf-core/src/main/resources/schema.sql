create table book (
    isbn        varchar(20) primary key,
    title       varchar(200) not null,
    author      varchar(100) not null,
    price_cents bigint       not null,
    stock       int          not null,
    version     bigint       not null default 1
);
