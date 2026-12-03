package org.example.config;

import org.example.model.Product;
import org.example.structure.SynchronizedBTreeStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StoreConfiguration {

    @Bean
    public SynchronizedBTreeStore<Integer, Product> productStore(){
        return new SynchronizedBTreeStore<>(Product::getArticle);
    }
}
