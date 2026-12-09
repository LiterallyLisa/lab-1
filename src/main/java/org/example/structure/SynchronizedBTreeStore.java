package org.example.structure;

import java.util.Collection;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Потокобезопасная обёртка над BTreeStore (паттерн «декоратор»).
 * Чтение использует общую блокировку, изменение — эксклюзивную.
 */
public class SynchronizedBTreeStore<K extends Comparable<K>, T> implements EntityStore<K, T> {

    private BTreeStore<K, T> store;
    private final Function<? super T, ? extends K> keyExtractor;
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    public SynchronizedBTreeStore(Function<? super T, ? extends K> keyExtractor) {
        this.keyExtractor = Objects.requireNonNull(keyExtractor, "keyExtractor");
        this.store = new BTreeStore<>(keyExtractor);
    }

    @Override
    public void add(T entity) {
        write(() -> store.add(entity));
    }

    @Override
    public T findByKey(K key) {
        return read(() -> store.findByKey(key));
    }

    /** Поиск с посещёнными узлами — используется визуализацией B-дерева. */
    public T findByKey(K key, Consumer<? super BTreeNode<K, T>> visitor) {
        return read(() -> store.findByKey(key, visitor));
    }

    @Override
    public boolean removeByKey(K key) {
        return writeResult(() -> store.removeByKey(key));
    }

    /**
     * Атомарно заменяет запись. Возвращает null, если старый ключ не найден.
     * Предикат позволяет вызывающему слою ограничить редактирование определёнными типами.
     */
    public T replaceByKey(K oldKey, T replacement, Predicate<? super T> updateAllowed) {
        Objects.requireNonNull(replacement, "replacement");
        Objects.requireNonNull(updateAllowed, "updateAllowed");
        lock.writeLock().lock();
        try {
            T current = store.findByKey(oldKey);
            if (current == null) {
                return null;
            }
            if (!updateAllowed.test(current)) {
                throw new UnsupportedOperationException("Запись доступна только для чтения");
            }

            K newKey = Objects.requireNonNull(keyExtractor.apply(replacement), "key");
            T collision = store.findByKey(newKey);
            if (collision != null && !Objects.equals(oldKey, newKey)) {
                throw new IllegalArgumentException("Ключ уже существует: " + newKey);
            }

            store.removeByKey(oldKey);
            try {
                store.add(replacement);
            } catch (RuntimeException error) {
                store.add(current); // откат, если новая запись неожиданно не добавилась
                throw error;
            }
            return current;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** Атомарно заменяет всё дерево уже построенной структурой. Владение передаётся обёртке. */
    public void replaceWith(BTreeStore<K, T> replacement) {
        Objects.requireNonNull(replacement, "replacement");
        write(() -> store = replacement);
    }

    /** Строит новое дерево и заменяет текущее только после успешного добавления всех элементов. */
    public void replaceAll(Collection<? extends T> entities) {
        Objects.requireNonNull(entities, "entities");
        lock.writeLock().lock();
        try {
            BTreeStore<K, T> replacement = new BTreeStore<>(keyExtractor);
            for (T entity : entities) {
                replacement.add(entity);
            }
            store = replacement;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** Изменяет копию дерева под блокировкой; при ошибке исходные данные сохраняются. */
    public int transformAtomically(Consumer<BTreeStore<K, T>> operation) {
        return writeResult(() -> {
            BTreeStore<K, T> copy = store.copy();
            operation.accept(copy);
            store = copy;
            return copy.size();
        });
    }

    @Override
    public int size() {
        return read(() -> store.size());
    }

    public void forEach(Consumer<? super T> action) {
        read(() -> {
            store.forEach(action);
            return null;
        });
    }

    public void forEachInRange(K from, K to, Consumer<? super T> action) {
        read(() -> {
            store.forEachInRange(from, to, action);
            return null;
        });
    }

    public TreeStats getStats() {
        return read(() -> store.getStats());
    }

    /** Возвращает отдельную копию узлов дерева для безопасной визуализации. */
    public BTreeStore<K, T> snapshotTree() {
        return read(() -> store.copy());
    }

    public String validateStructure() {
        return read(() -> store.validateStructure());
    }

    private <R> R read(Supplier<R> action) {
        lock.readLock().lock();
        try {
            return action.get();
        } finally {
            lock.readLock().unlock();
        }
    }

    private void write(Runnable action) {
        lock.writeLock().lock();
        try {
            action.run();
        } finally {
            lock.writeLock().unlock();
        }
    }

    private <R> R writeResult(Supplier<R> action) {
        lock.writeLock().lock();
        try {
            return action.get();
        } finally {
            lock.writeLock().unlock();
        }
    }
}
