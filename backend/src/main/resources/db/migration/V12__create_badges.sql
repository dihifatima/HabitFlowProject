CREATE TABLE badge (
                       code        varchar(30)  PRIMARY KEY,
                       label       varchar(80)  NOT NULL,
                       description varchar(255) NOT NULL,
                       threshold   integer      NOT NULL UNIQUE CHECK (threshold > 0)
);

CREATE TABLE user_badge (
                            user_id    bigint      NOT NULL REFERENCES public._user (id) ON DELETE CASCADE,
                            badge_code varchar(30) NOT NULL REFERENCES badge (code),
                            awarded_on date        NOT NULL,
                            PRIMARY KEY (user_id, badge_code)
);

INSERT INTO badge (code, label, description, threshold) VALUES
                                                            ('FIRST_STEP', 'Premier pas',            'Réussir une première période de suivi.',                1),
                                                            ('STREAK_3',   'Trois de suite',         'Réussir 3 périodes de suite sur la même habitude.',     3),
                                                            ('STREAK_7',   'Sept périodes de suite', 'Réussir 7 périodes de suite sur la même habitude.',     7),
                                                            ('STREAK_14',  'Deux séries de sept',    'Réussir 14 périodes de suite sur la même habitude.',    14),
                                                            ('STREAK_30',  'Marathon',               'Réussir 30 périodes de suite sur la même habitude.',    30);