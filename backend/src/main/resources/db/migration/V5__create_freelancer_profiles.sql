CREATE TABLE freelancer_profiles (
    user_id BIGINT PRIMARY KEY REFERENCES users(id),
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    middle_name VARCHAR(100),
    university VARCHAR(255),
    github_url VARCHAR(255),
    about TEXT
);