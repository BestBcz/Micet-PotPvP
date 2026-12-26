package eu.revils.revilspvp.kt.util;

@FunctionalInterface
public interface Callback<T> {
    void callback(T value);
}
