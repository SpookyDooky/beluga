alter table scraping_definition add column format varchar not null default 'HTML';

create table json_extraction_definition
(
    id    bigint primary key,
    path  varchar not null,
    field varchar not null,
    constraint fk_extraction_definition_id
        foreign key (id)
            references extraction_definition (id)
);
