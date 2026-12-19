ALTER TABLE yearbook_cover
    ADD COLUMN dedication_title VARCHAR(48) NOT NULL DEFAULT '' AFTER title;
