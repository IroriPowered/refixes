package com.hypixel.hytale.component;
public final class Store<E> {
private final E data;
public Store(E data) {this.data=data;}
public E getExternalData() {return data;}
@SuppressWarnings("unchecked") public <T> T getComponent(Ref<E> ref,ComponentType<E,T> type) {return (T)(ref.components.containsKey(type)?ref.components.get(type):ref.component);}
}
