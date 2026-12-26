package eu.revils.revilspvp.kt.redis;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public final class RedisCredentials {
    private String host = "localhost";
    private int port = 6379;
    private String password;
    private int dbId;

    public boolean shouldAuthenticate() {
        return password != null && password.codePoints().anyMatch(c -> !Character.isWhitespace(c) && !Character.isSpaceChar(c));
    }

    public static final class Builder {
        @Getter private final RedisCredentials credentials = new RedisCredentials();

        public Builder host(String host) {
            credentials.host = host;
            return this;
        }

        public Builder port(int port) {
            credentials.port = port;
            return this;
        }

        public Builder password(String password) {
            credentials.password = password;
            return this;
        }

        public Builder dbId(int dbId) {
            credentials.dbId = dbId;
            return this;
        }

        public RedisCredentials build() {
            return credentials;
        }
    }
}
