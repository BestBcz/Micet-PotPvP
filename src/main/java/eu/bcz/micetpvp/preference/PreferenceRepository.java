package eu.bcz.micetpvp.preference;
import java.io.IOException;
import java.util.UUID;
public interface PreferenceRepository {
    PlayerPreferences load(UUID uuid) throws IOException;
    void save(UUID uuid, PlayerPreferences snapshot) throws IOException;
}
