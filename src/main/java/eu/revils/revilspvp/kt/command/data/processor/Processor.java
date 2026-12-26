package eu.revils.revilspvp.kt.command.data.processor;

@FunctionalInterface
public interface Processor<T, R> {
    R process(T type);
}
