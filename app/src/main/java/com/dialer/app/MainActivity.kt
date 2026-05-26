package com.dialer.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.textfield.TextInputEditText
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var dialPadInput: TextInputEditText
    private lateinit var contactsRecyclerView: RecyclerView
    private lateinit var popularContactsRecyclerView: RecyclerView
    private val allContacts = mutableListOf<Contact>()
    private val filteredContacts = mutableListOf<Contact>()
    private val popularContacts = mutableListOf<Contact>()
    
    // T9 mapping for Russian and English
    private val t9Map = mapOf(
        '2' to listOf('a', 'b', 'c', 'а', 'б', 'в'),
        '3' to listOf('d', 'e', 'f', 'д', 'е', 'ё', 'ф'),
        '4' to listOf('g', 'h', 'i', 'г', 'з', 'и'),
        '5' to listOf('j', 'k', 'l', 'й', 'к', 'л'),
        '6' to listOf('m', 'n', 'o', 'м', 'н', 'о'),
        '7' to listOf('p', 'q', 'r', 's', 'п', 'р', 'с', 'т'),
        '8' to listOf('t', 'u', 'v', 'у', 'ф', 'х'),
        '9' to listOf('w', 'x', 'y', 'z', 'щ', 'ъ', 'ы', 'ь', 'э', 'ю', 'я')
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        dialPadInput = findViewById(R.id.dialPadInput)
        contactsRecyclerView = findViewById(R.id.contactsRecyclerView)
        popularContactsRecyclerView = findViewById(R.id.popularContactsRecyclerView)

        contactsRecyclerView.layoutManager = LinearLayoutManager(this)
        popularContactsRecyclerView.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) 
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), 1)
        } else {
            loadContacts()
        }

        dialPadInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString() ?: ""
                if (query.isEmpty()) {
                    showPopularContacts(true)
                    filteredContacts.clear()
                } else {
                    showPopularContacts(false)
                    searchContacts(query)
                }
                contactsRecyclerView.adapter?.notifyDataSetChanged()
            }
        })

        setupDialPad()
    }

    private fun loadContacts() {
        val cursor = contentResolver.query(
            android.provider.ContactsContract.Contacts.CONTENT_URI,
            null, null, null, null
        )

        cursor?.use {
            val nameIndex = it.getColumnIndex(android.provider.ContactsContract.Contacts.DISPLAY_NAME)
            val idIndex = it.getColumnIndex(android.provider.ContactsContract.Contacts._ID)

            while (it.moveToNext()) {
                val name = it.getString(nameIndex) ?: continue
                val contactId = it.getString(idIndex) ?: continue

                // Get phone numbers
                val phoneCursor = contentResolver.query(
                    android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    null,
                    "${android.provider.ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                    arrayOf(contactId),
                    null
                )

                phoneCursor?.use { pc ->
                    val numberIndex = pc.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (pc.moveToNext()) {
                        val number = pc.getString(numberIndex) ?: continue
                        allContacts.add(Contact(name, number))
                    }
                }
            }
        }

        // Simulate popular contacts (first 5 contacts or most frequently used)
        popularContacts.addAll(allContacts.take(5))
        
        showPopularContacts(true)
    }

    private fun showPopularContacts(show: Boolean) {
        popularContactsRecyclerView.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            popularContactsRecyclerView.adapter = ContactAdapter(popularContacts) { contact ->
                makeCall(contact.number)
            }
        }
    }

    private fun searchContacts(query: String) {
        filteredContacts.clear()
        val normalizedQuery = query.lowercase().replace(Regex("[^0-9]"), "")

        for (contact in allContacts) {
            if (matchesT9(contact.name, normalizedQuery) || contact.number.contains(normalizedQuery)) {
                filteredContacts.add(contact)
            }
        }

        contactsRecyclerView.adapter = ContactAdapter(filteredContacts) { contact ->
            makeCall(contact.number)
        }
    }

    private fun matchesT9(name: String, digits: String): Boolean {
        val normalizedName = name.lowercase(Locale.getDefault())
        var digitIndex = 0

        for (char in normalizedName) {
            if (digitIndex >= digits.length) break
            
            val currentDigit = digits[digitIndex]
            val mappedChars = t9Map[currentDigit] ?: emptyList()
            
            if (mappedChars.contains(char)) {
                digitIndex++
            }
        }

        return digitIndex == digits.length
    }

    private fun setupDialPad() {
        val buttons = mapOf(
            R.id.btn1 to "1", R.id.btn2 to "2", R.id.btn3 to "3",
            R.id.btn4 to "4", R.id.btn5 to "5", R.id.btn6 to "6",
            R.id.btn7 to "7", R.id.btn8 to "8", R.id.btn9 to "9",
            R.id.btnStar to "*", R.id.btn0 to "0", R.id.btnHash to "#"
        )

        for ((btnId, digit) in buttons) {
            findViewById<ImageButton>(btnId).setOnClickListener {
                dialPadInput.setText(dialPadInput.text.toString() + digit)
                dialPadInput.setSelection(dialPadInput.text.length)
            }
        }

        findViewById<ImageButton>(R.id.btnCall).setOnClickListener {
            val number = dialPadInput.text.toString()
            if (number.isNotEmpty()) {
                makeCall(number)
            }
        }

        findViewById<ImageButton>(R.id.btnDelete).setOnClickListener {
            val currentText = dialPadInput.text.toString()
            if (currentText.isNotEmpty()) {
                dialPadInput.setText(currentText.dropLast(1))
                dialPadInput.setSelection(dialPadInput.text.length)
            }
        }
    }

    private fun makeCall(number: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) 
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE), 2)
        } else {
            startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadContacts()
        }
    }
}

data class Contact(val name: String, val number: String)

class ContactAdapter(private val contacts: List<Contact>, private val onItemClick: (Contact) -> Unit) : 
    RecyclerView.Adapter<ContactAdapter.ContactViewHolder>() {

    class ContactViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val nameText: TextView = itemView.findViewById(R.id.contactName)
        val numberText: TextView = itemView.findViewById(R.id.contactNumber)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContactViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_contact, parent, false)
        return ContactViewHolder(view)
    }

    override fun onBindViewHolder(holder: ContactViewHolder, position: Int) {
        val contact = contacts[position]
        holder.nameText.text = contact.name
        holder.numberText.text = contact.number
        holder.itemView.setOnClickListener { onItemClick(contact) }
    }

    override fun getItemCount() = contacts.size
}
