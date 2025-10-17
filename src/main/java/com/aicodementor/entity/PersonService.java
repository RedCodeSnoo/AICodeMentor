package com.aicodementor.entity;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.List;

@ApplicationScoped
public class PersonService {
  @PersistenceContext
  EntityManager em;

  @Transactional
  public Person save(String nom, String prenom) {
    Person person = new Person(nom, prenom);
    em.persist(person);
    return person;
  }

  public List<Person> findAll() {
    return em.createQuery("SELECT p FROM Person p", Person.class).getResultList();
  }
}
