-- Remove adoption posts and dependent rows
DELETE FROM pet_post_interests
 WHERE post_id IN (SELECT post_id FROM pet_posts WHERE post_type = 'ADOPTION');

DELETE FROM pet_post_reactions
 WHERE post_id IN (SELECT post_id FROM pet_posts WHERE post_type = 'ADOPTION');

DELETE FROM pet_posts WHERE post_type = 'ADOPTION';