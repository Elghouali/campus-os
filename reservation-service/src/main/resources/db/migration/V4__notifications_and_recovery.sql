CREATE TABLE campus_notice_read (
 username VARCHAR(80) PRIMARY KEY REFERENCES users(username),
 seen_at TIMESTAMP WITH TIME ZONE NOT NULL
);
INSERT INTO users(username,password,enabled) VALUES ('system-recovery','{noop}disabled-system-account',FALSE);
