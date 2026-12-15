package com.hypixel.hytale.component;
import java.util.HashMap;
import java.util.Map;
public final class Ref<E> {
private final Store<E> store;
public final Object component;
public final Map<ComponentType<E,?>,Object> components=new HashMap<>();
public boolean valid = true;
public Ref(Store<E> store,Object component) {this.store=store;this.component=component;}
public Store<E> getStore() {return store;}
public boolean isValid() {return valid;}
}
