package com.example.historique.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "CALCUL-SERVICE")
public interface CalculClient {

    @GetMapping("/calcul/somme")
    int somme(@RequestParam("a") int a, @RequestParam("b") int b);

    @GetMapping("/calcul/soustraction")
    int soustraction(@RequestParam("a") int a, @RequestParam("b") int b);

    @GetMapping("/calcul/produit")
    int produit(@RequestParam("a") int a, @RequestParam("b") int b);

    @GetMapping("/calcul/division")
    double division(@RequestParam("a") int a, @RequestParam("b") int b);

    default double calculer(String operateur, int a, int b) {
        return switch (operateur.toLowerCase()) {
            case "somme" -> somme(a, b);
            case "soustraction" -> soustraction(a, b);
            case "produit" -> produit(a, b);
            case "division" -> division(a, b);
            default -> throw new IllegalArgumentException("Opérateur inconnu : " + operateur);
        };
    }
}