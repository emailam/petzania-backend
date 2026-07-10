ALTER TABLE users DROP COLUMN IF EXISTS profile_picture_url;
ALTER TABLE users ADD COLUMN profile_picture_media_id UUID NULL;
ALTER TABLE users ADD CONSTRAINT fk_user_profile_picture_media
    FOREIGN KEY (profile_picture_media_id) REFERENCES media(media_id) ON DELETE SET NULL;

DROP TABLE IF EXISTS pets_vaccines_urls CASCADE;
CREATE TABLE pets_vaccines_media_ids (
    pet_id UUID NOT NULL REFERENCES pets(pet_id) ON DELETE CASCADE,
    vaccine_media_id UUID NOT NULL REFERENCES media(media_id) ON DELETE CASCADE
);

DROP TABLE IF EXISTS pets_pictures_urls CASCADE;
CREATE TABLE pets_pictures_media_ids (
    pet_id UUID NOT NULL REFERENCES pets(pet_id) ON DELETE CASCADE,
    picture_media_id UUID NOT NULL REFERENCES media(media_id) ON DELETE CASCADE
);

ALTER TABLE messages ADD COLUMN media_id UUID NULL;
ALTER TABLE messages ADD CONSTRAINT fk_message_media
    FOREIGN KEY (media_id) REFERENCES media(media_id) ON DELETE SET NULL;
