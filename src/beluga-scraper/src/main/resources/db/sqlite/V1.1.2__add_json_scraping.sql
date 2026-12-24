alter table scraping_definition add column format varchar not null default 'HTML';

create table json_extraction_definition
(
    id    integer primary key,
    path  varchar not null,
    field varchar not null,
    foreign key (id) references extraction_definition (id)
);
