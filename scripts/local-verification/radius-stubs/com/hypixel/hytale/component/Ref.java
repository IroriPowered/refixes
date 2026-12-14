package com.hypixel.hytale.component;
public final class Ref<E> {
private final Store<E> store;
public final Object component;
public boolean valid = true;
public Ref(Store<E> store,Object component) {this.store=store;this.component=component;}
public Store<E> getStore() {return store;}
public boolean isValid() {return valid;}
}
